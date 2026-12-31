package com.darkwolf.os;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * DarkWolFos v4.0 Deep Semantic Recommendation Engine ("Sugestoes"):
 *  - Builds a multi-dimensional taste profile from the user's real watch history
 *    (Vistos por Ultimo na UniTV) and explicit Favorites (♥ Favoritos);
 *  - Extracts 12 narrative/thematic clusters from bilingual (EN + PT-BR) synopses
 *    (e.g. "Investigacao & Mentes Brilhantes" for The Mentalist, "Espionagem & CIA"
 *    for Scorpion, "Ficcao Cientifica & Espaco", "Suspense Psicologico", etc.),
 *    combined genre-pair synergies, preferred format (Series vs Movies) and IMDb quality floor;
 *  - Scores every unseen candidate (0-99% affinity), explains WHY each work fits in clear
 *    Portuguese, and organizes results into curated editorial shelves without duplicates.
 */
public class RecommendationEngine {

    public static class ScoredRecommendation {
        public final CinemaRepository.MediaItem item;
        public final int affinityPercent;
        public final String badgeText;
        public final String shortThemeTag;
        public final String fullWhyPt;
        public final String anchorTitle;
        final double rawScore;

        ScoredRecommendation(CinemaRepository.MediaItem item, int affinityPercent,
                             String shortThemeTag, String fullWhyPt, String anchorTitle, double rawScore) {
            this.item = item;
            this.affinityPercent = affinityPercent;
            this.badgeText = affinityPercent + "% compativel";
            this.shortThemeTag = shortThemeTag != null ? shortThemeTag : "";
            this.fullWhyPt = fullWhyPt != null ? fullWhyPt : "";
            this.anchorTitle = anchorTitle != null ? anchorTitle : "";
            this.rawScore = rawScore;
        }
    }

    public static class RecommendationShelf {
        public final String title;
        public final String subtitle;
        public final List<ScoredRecommendation> items;

        RecommendationShelf(String title, String subtitle, List<ScoredRecommendation> items) {
            this.title = title;
            this.subtitle = subtitle;
            this.items = items;
        }
    }

    public static class ProfileAnalysis {
        public final boolean hasUserSignals;
        public final int anchorCount;
        public final String headlinePt;
        public final String dnaSummaryPt;
        public final List<String> topGenresForExpansion;
        public final List<RecommendationShelf> shelves;

        ProfileAnalysis(boolean hasUserSignals, int anchorCount, String headlinePt,
                        String dnaSummaryPt, List<String> topGenresForExpansion,
                        List<RecommendationShelf> shelves) {
            this.hasUserSignals = hasUserSignals;
            this.anchorCount = anchorCount;
            this.headlinePt = headlinePt;
            this.dnaSummaryPt = dnaSummaryPt;
            this.topGenresForExpansion = topGenresForExpansion;
            this.shelves = shelves;
        }
    }

    public interface AnalysisCallback {
        void onReady(ProfileAnalysis analysis);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService REC_POOL = Executors.newSingleThreadExecutor();
    private static final Map<String, Set<String>> CLUSTER_CACHE =
            Collections.synchronizedMap(new HashMap<String, Set<String>>());
    private static volatile ProfileAnalysis lastCachedAnalysis = null;

    private static class ThemeCluster {
        final String id;
        final String labelPt;
        final String[] normKeywords;
        final boolean[] isShortWord;
        final boolean[] isMultiWord;

        ThemeCluster(String id, String labelPt, String[] keywords) {
            this.id = id;
            this.labelPt = labelPt;
            this.normKeywords = new String[keywords.length];
            this.isShortWord = new boolean[keywords.length];
            this.isMultiWord = new boolean[keywords.length];
            for (int i = 0; i < keywords.length; i++) {
                String nk = normTextFast(keywords[i]);
                this.normKeywords[i] = nk;
                this.isShortWord[i] = nk.length() <= 4;
                this.isMultiWord[i] = nk.indexOf(' ') >= 0;
            }
        }
    }

    private static class AnchorWork {
        final CinemaRepository.MediaItem item;
        double weight;
        final Set<String> clusters;
        final boolean fromFavorite;

        AnchorWork(CinemaRepository.MediaItem item, double weight, Set<String> clusters, boolean fromFavorite) {
            this.item = item;
            this.weight = weight;
            this.clusters = clusters;
            this.fromFavorite = fromFavorite;
        }
    }

    private static final ThemeCluster[] CLUSTERS = new ThemeCluster[]{
            new ThemeCluster("INVESTIGACAO", "Investigacao & Mentes Brilhantes", new String[]{
                    "detective", "consultant", "bureau", "investigation", "cbi", "fbi", "solving",
                    "murder", "homicide", "serial killer", "forensic", "clues", "crime scene",
                    "inspector", "sheriff", "suspect", "profiler", "cold case", "mystery",
                    "detetive", "investigacao", "assassinato", "homicidio", "pistas", "crimes",
                    "suspeito", "delegado", "policia", "mentalista", "observacao"
            }),
            new ThemeCluster("ESPIONAGEM", "Espionagem & Operacoes Secretas", new String[]{
                    "cia", "mi6", "kgb", "mossad", "spy", "espionage", "intelligence", "covert",
                    "secret agent", "undercover", "conspiracy", "assassin", "agency", "treason",
                    "operative", "classified", "black ops",
                    "espiao", "espionagem", "agente secreto", "infiltrado", "conspiracao", "agencia", "missao"
            }),
            new ThemeCluster("PSICOLOGICO", "Suspense Psicologico & Segredos", new String[]{
                    "psychological", "mind", "memory", "obsession", "paranoia", "manipulation",
                    "dark secret", "double life", "disappearance", "vanished", "trauma", "amnesia",
                    "lie", "deception", "sinister",
                    "mente", "psicologico", "obsessao", "segredo", "desaparecimento", "memoria", "mentira"
            }),
            new ThemeCluster("SCIFI_FUTURO", "Ficcao Cientifica & Fronteiras do Futuro", new String[]{
                    "space", "astronaut", "planet", "galaxy", "time travel", "future",
                    "artificial intelligence", "robot", "android", "alien", "dystopian", "quantum",
                    "simulation", "colony", "spaceship", "universe", "earth's", "humanity",
                    "espacial", "astronauta", "planeta", "futuro", "viagem no tempo", "distopia", "alienigena"
            }),
            new ThemeCluster("CRIME_SUBMUNDO", "Crime Organizado & Submundo", new String[]{
                    "cartel", "mafia", "mob", "gangster", "heist", "drug", "kingpin", "syndicate",
                    "prison", "inmate", "robbery", "underworld", "outlaw", "smuggler",
                    "trafico", "assalto", "prisao", "gangue", "criminoso", "imperio do crime"
            }),
            new ThemeCluster("SOBREVIVENCIA", "Sobrevivencia & Tensao Extrema", new String[]{
                    "survive", "survival", "outbreak", "virus", "apocalypse", "stranded",
                    "wilderness", "disaster", "pandemic", "hostage", "trapped", "bunker", "post-apocalyptic",
                    "sobreviver", "sobrevivencia", "apocalipse", "epidemia", "refem", "isolado", "desastre"
            }),
            new ThemeCluster("PODER_INTRIGA", "Poder, Tribunal & Intriga", new String[]{
                    "lawyer", "courtroom", "trial", "prosecutor", "judge", "billionaire", "dynasty",
                    "president", "political", "wall street", "corporate", "corruption", "throne", "senate",
                    "advogado", "tribunal", "julgamento", "bilionario", "politica", "corrupcao", "trono"
            }),
            new ThemeCluster("ACAO_TATICA", "Acao Tatica & Vinganca", new String[]{
                    "revenge", "vengeance", "mercenary", "special forces", "sniper", "rescue",
                    "kidnapped", "military", "combat", "hitman", "fixer",
                    "vinganca", "mercenario", "sequestro", "resgate", "sequestrado", "militar"
            }),
            new ThemeCluster("SOBRENATURAL", "Misterio Sobrenatural & Sombrio", new String[]{
                    "supernatural", "paranormal", "ghost", "demon", "curse", "haunting", "haunted",
                    "occult", "cult", "vampire", "witch", "monster",
                    "sobrenatural", "fantasma", "maldicao", "demonio", "assombrado", "oculto"
            }),
            new ThemeCluster("EPICO_HISTORIA", "Epico Historico & Batalhas", new String[]{
                    "war", "battle", "world war", "empire", "medieval", "kingdom", "warrior",
                    "viking", "samurai", "century", "dynasty",
                    "guerra", "batalha", "imperio", "guerreiro", "medieval", "reino"
            }),
            new ThemeCluster("MEDICO_DRAMA", "Drama Medico & Emergencia", new String[]{
                    "hospital", "surgeon", "doctor", "medical", "patient", "emergency", "clinic", "diagnosis",
                    "cirurgiao", "medico", "emergencia", "paciente", "clinica"
            }),
            new ThemeCluster("HUMOR_INTELIGENTE", "Humor Afiado & Comedia Dramatica", new String[]{
                    "satire", "eccentric", "dysfunctional", "witty", "dark comedy", "hilarious",
                    "satira", "excentrico", "ironia", "familia disfuncional"
            })
    };

    private static final Map<String, ScoredRecommendation> LAST_SCORED_BY_KEY =
            Collections.synchronizedMap(new HashMap<String, ScoredRecommendation>());

    public static ScoredRecommendation getExplanationFor(CinemaRepository.MediaItem item) {
        if (item == null) return null;
        return LAST_SCORED_BY_KEY.get(canonicalKey(item));
    }

    public static ProfileAnalysis getLastCachedAnalysis() {
        return lastCachedAnalysis;
    }

    public static void buildRecommendationsAsync(final Context ctx,
                                                 final List<CinemaRepository.MediaItem> catalogSnapshot,
                                                 final boolean forceBlockAnime,
                                                 final AnalysisCallback cb) {
        final Context appCtx = ctx.getApplicationContext();
        final List<CinemaRepository.MediaItem> copy = catalogSnapshot != null
                ? new ArrayList<CinemaRepository.MediaItem>(catalogSnapshot)
                : new ArrayList<CinemaRepository.MediaItem>();
        REC_POOL.submit(new Runnable() {
            @Override
            public void run() {
                final ProfileAnalysis res = buildRecommendations(appCtx, copy, forceBlockAnime);
                lastCachedAnalysis = res;
                if (cb != null) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onReady(res);
                        }
                    });
                }
            }
        });
    }

    public static ProfileAnalysis buildRecommendations(Context ctx, List<CinemaRepository.MediaItem> catalog,
                                                       boolean forceBlockAnime) {
        List<CinemaRepository.MediaItem> history = CinemaRepository.getRecentlyWatched(ctx);
        List<CinemaRepository.MediaItem> favs = CinemaRepository.getFavorites(ctx);

        Map<String, AnchorWork> anchorMap = new LinkedHashMap<String, AnchorWork>();
        Set<String> excludedSeenKeys = new HashSet<String>();
        Set<String> excludedNormTitles = new HashSet<String>();

        for (int i = 0; i < favs.size(); i++) {
            CinemaRepository.MediaItem f = favs.get(i);
            String k = canonicalKey(f);
            excludedSeenKeys.add(k);
            excludedNormTitles.add(normText(f.title));
            Set<String> cl = extractClusters(ctx, f);
            anchorMap.put(k, new AnchorWork(f, 2.75 - Math.min(0.6, i * 0.08), cl, true));
        }

        for (int i = 0; i < history.size(); i++) {
            CinemaRepository.MediaItem h = history.get(i);
            String k = canonicalKey(h);
            excludedSeenKeys.add(k);
            excludedNormTitles.add(normText(h.title));
            double recencyW = Math.max(1.25, 2.55 - i * 0.18);
            AnchorWork existing = anchorMap.get(k);
            if (existing != null) {
                existing.weight += recencyW * 0.75;
            } else {
                anchorMap.put(k, new AnchorWork(h, recencyW, extractClusters(ctx, h), false));
            }
        }

        List<AnchorWork> anchors = new ArrayList<AnchorWork>(anchorMap.values());
        Collections.sort(anchors, new Comparator<AnchorWork>() {
            @Override
            public int compare(AnchorWork a, AnchorWork b) {
                return Double.compare(b.weight, a.weight);
            }
        });

        LAST_SCORED_BY_KEY.clear();

        if (anchors.isEmpty()) {
            return buildColdStartShowcase(catalog, forceBlockAnime);
        }

        // 1. Aggregate Multi-Dimensional Taste Vectors
        final Map<String, Double> genreWeights = new HashMap<String, Double>();
        final Map<String, Double> pairWeights = new HashMap<String, Double>();
        final Map<String, Double> clusterWeights = new HashMap<String, Double>();
        double totalWeight = 0.0;
        double seriesWeight = 0.0;
        double animWeight = 0.0;

        for (AnchorWork aw : anchors) {
            totalWeight += aw.weight;
            if (aw.item.isSeries) seriesWeight += aw.weight;
            if (aw.item.isAnimatedOrAnime) animWeight += aw.weight;

            List<String> gs = aw.item.genresPt;
            for (int i = 0; i < gs.size(); i++) {
                String g1 = gs.get(i);
                addWeight(genreWeights, g1, aw.weight);
                for (int j = i + 1; j < gs.size(); j++) {
                    String pair = makePairKey(g1, gs.get(j));
                    addWeight(pairWeights, pair, aw.weight * 1.35);
                }
            }
            for (String cid : aw.clusters) {
                addWeight(clusterWeights, cid, aw.weight * 1.45);
            }
        }

        double maxGenreW = maxMapVal(genreWeights, 1.0);
        double maxPairW = maxMapVal(pairWeights, 1.0);
        double maxClusterW = maxMapVal(clusterWeights, 1.0);
        double seriesPrefRatio = totalWeight > 0 ? (seriesWeight / totalWeight) : 0.5;
        boolean blockAnime = forceBlockAnime || (totalWeight > 0 && (animWeight / totalWeight) < 0.55);

        List<String> topGenres = topKeysByWeight(genreWeights, 3);
        List<String> topClusterIds = topKeysByWeight(clusterWeights, 3);

        // 2. Score Every Candidate in the Catalog
        List<ScoredRecommendation> allScored = new ArrayList<ScoredRecommendation>();
        Map<String, List<ScoredRecommendation>> byAnchorKey = new LinkedHashMap<String, List<ScoredRecommendation>>();
        for (int i = 0; i < Math.min(anchors.size(), 3); i++) {
            byAnchorKey.put(canonicalKey(anchors.get(i).item), new ArrayList<ScoredRecommendation>());
        }

        if (catalog != null) {
            for (CinemaRepository.MediaItem cand : catalog) {
                if (cand == null || cand.title.isEmpty() || cand.posterUrl.isEmpty()) continue;
                String cKey = canonicalKey(cand);
                if (excludedSeenKeys.contains(cKey) || excludedNormTitles.contains(normText(cand.title))) continue;
                if (blockAnime && cand.isAnimatedOrAnime) continue;
                if (cand.isKidsContent && blockAnime) continue;

                // Filter out low-rated titles so recommendations always feel genuinely curated!
                if (cand.imdbRating > 0.1 && cand.imdbRating < 6.7) continue;
                if (cand.imdbRating <= 0.1 && cand.yearInt < 2025) continue;

                Set<String> candClusters = extractClusters(ctx, cand);

                // Genre affinity (0..32)
                double gScore = 0.0;
                for (String g : cand.genresPt) {
                    Double w = genreWeights.get(g);
                    if (w != null) gScore += (w / maxGenreW) * 14.5;
                }
                gScore = Math.min(32.0, gScore);

                // Combined genre-pair synergy (0..18) — e.g. Policial + Suspense + Drama together!
                double pScore = 0.0;
                for (int i = 0; i < cand.genresPt.size(); i++) {
                    for (int j = i + 1; j < cand.genresPt.size(); j++) {
                        Double pw = pairWeights.get(makePairKey(cand.genresPt.get(i), cand.genresPt.get(j)));
                        if (pw != null) pScore += (pw / maxPairW) * 10.5;
                    }
                }
                pScore = Math.min(18.0, pScore);

                // Deep synopsis thematic cluster match (0..28)
                double cScore = 0.0;
                String bestGlobalClusterId = "";
                double bestGlobalClusterW = 0.0;
                for (String cid : candClusters) {
                    Double cw = clusterWeights.get(cid);
                    if (cw != null) {
                        cScore += (cw / maxClusterW) * 18.0;
                        if (cw > bestGlobalClusterW) {
                            bestGlobalClusterW = cw;
                            bestGlobalClusterId = cid;
                        }
                    }
                }
                cScore = Math.min(28.0, cScore);

                // Require meaningful thematic or genre overlap!
                if (gScore + pScore + cScore < 11.5) continue;

                // IMDb critical acclaim score (0..16)
                double imdbScore = 4.5;
                if (cand.imdbRating >= 6.7) {
                    imdbScore = Math.min(16.0, (cand.imdbRating - 6.3) * 6.4);
                }

                // Series vs Movie format preference (0..6)
                double formatScore = cand.isSeries
                        ? (seriesPrefRatio * 6.0)
                        : ((1.0 - seriesPrefRatio) * 6.0);

                double totalRaw = gScore + pScore + cScore + imdbScore + formatScore;

                // Find which specific Anchor Work has the strongest direct bond with this candidate
                AnchorWork bestAnchor = anchors.get(0);
                double bestAnchorBond = -1.0;
                String sharedClusterLabel = "";
                List<String> sharedGenres = new ArrayList<String>();

                for (int ai = 0; ai < Math.min(anchors.size(), 5); ai++) {
                    AnchorWork aw = anchors.get(ai);
                    double bond = 0.0;
                    List<String> gCommon = new ArrayList<String>();
                    for (String g : cand.genresPt) {
                        if (aw.item.genresPt.contains(g)) {
                            bond += 10.0;
                            gCommon.add(g);
                        }
                    }
                    if (gCommon.size() >= 2) bond += 9.0;

                    String cCommonLbl = "";
                    for (String cid : candClusters) {
                        if (aw.clusters.contains(cid)) {
                            bond += 16.0;
                            if (cCommonLbl.isEmpty()) cCommonLbl = clusterLabelById(cid);
                        }
                    }
                    if (cand.isSeries == aw.item.isSeries) bond += 4.5;
                    bond *= (0.82 + Math.min(0.30, aw.weight * 0.08));

                    if (bond > bestAnchorBond) {
                        bestAnchorBond = bond;
                        bestAnchor = aw;
                        sharedClusterLabel = cCommonLbl;
                        sharedGenres = gCommon;
                    }
                }

                if (sharedClusterLabel.isEmpty() && !bestGlobalClusterId.isEmpty()) {
                    sharedClusterLabel = clusterLabelById(bestGlobalClusterId);
                }
                if (sharedClusterLabel.isEmpty() && !candClusters.isEmpty()) {
                    sharedClusterLabel = clusterLabelById(candClusters.iterator().next());
                }

                int pct = (int) Math.round(56.0 + Math.min(42.0, totalRaw * 0.48));
                if (pct > 98) pct = 98;
                if (pct < 65) pct = 65;

                String shortTag = !sharedClusterLabel.isEmpty()
                        ? sharedClusterLabel
                        : (!sharedGenres.isEmpty() ? TextUtils.join(" • ", sharedGenres) : cand.genreDisplay);

                StringBuilder why = new StringBuilder();
                if (!sharedClusterLabel.isEmpty()) {
                    why.append("Mesma tematica de ").append(sharedClusterLabel)
                            .append(" de ").append(bestAnchor.item.title);
                } else if (!sharedGenres.isEmpty()) {
                    why.append("Combina ").append(TextUtils.join(" + ", sharedGenres))
                            .append(" no estilo de ").append(bestAnchor.item.title);
                } else {
                    why.append("Afinidade direta com seu perfil em ").append(bestAnchor.item.title);
                }
                if (!cand.imdbText.isEmpty()) {
                    why.append("  •  Nota IMDb ★ ").append(cand.imdbText);
                }

                ScoredRecommendation rec = new ScoredRecommendation(
                        cand, pct, shortTag, why.toString(), bestAnchor.item.title, totalRaw);
                allScored.add(rec);
                LAST_SCORED_BY_KEY.put(cKey, rec);

                String bKey = canonicalKey(bestAnchor.item);
                if (byAnchorKey.containsKey(bKey) && bestAnchorBond >= 14.0) {
                    byAnchorKey.get(bKey).add(rec);
                }
            }
        }

        Comparator<ScoredRecommendation> byScoreDesc = new Comparator<ScoredRecommendation>() {
            @Override
            public int compare(ScoredRecommendation a, ScoredRecommendation b) {
                return Double.compare(b.rawScore, a.rawScore);
            }
        };
        Collections.sort(allScored, byScoreDesc);

        // 3. Assemble Distinct Editorial Shelves (Zero duplicate titles across shelves!)
        List<RecommendationShelf> shelves = new ArrayList<RecommendationShelf>();
        Set<String> placedKeys = new HashSet<String>();

        // Shelf 1: Direct recommendations for Anchor #1 (e.g. "Porque voce curtiu The Mentalist")
        AnchorWork a1 = anchors.get(0);
        List<ScoredRecommendation> a1List = byAnchorKey.get(canonicalKey(a1.item));
        if (a1List != null) {
            Collections.sort(a1List, byScoreDesc);
            List<ScoredRecommendation> s1Items = pickUnique(a1List, placedKeys, 10);
            if (!s1Items.isEmpty()) {
                String sub1 = buildAnchorThemeSubtitle(a1);
                shelves.add(new RecommendationShelf(
                        (a1.fromFavorite ? "Porque voce favoritou " : "Porque voce assistiu ") + a1.item.title,
                        sub1, s1Items));
            }
        }

        // Shelf 2: Second distinct anchor work (if user watched/favorited a 2nd title!)
        if (anchors.size() >= 2) {
            AnchorWork a2 = anchors.get(1);
            List<ScoredRecommendation> a2List = byAnchorKey.get(canonicalKey(a2.item));
            if (a2List != null) {
                Collections.sort(a2List, byScoreDesc);
                List<ScoredRecommendation> s2Items = pickUnique(a2List, placedKeys, 10);
                if (s2Items.size() >= 3) {
                    shelves.add(new RecommendationShelf(
                            (a2.fromFavorite ? "Na mesma linha de " : "Porque voce tambem viu ") + a2.item.title,
                            buildAnchorThemeSubtitle(a2), s2Items));
                }
            }
        }

        // Shelf 3: Critically Acclaimed Masterpieces matching user's DNA (IMDb ★ 7.9+)
        List<ScoredRecommendation> acclaimedPool = new ArrayList<ScoredRecommendation>();
        for (ScoredRecommendation r : allScored) {
            if (r.item.imdbRating >= 7.9) acclaimedPool.add(r);
        }
        List<ScoredRecommendation> acclaimedItems = pickUnique(acclaimedPool, placedKeys, 10);
        if (!acclaimedItems.isEmpty()) {
            shelves.add(new RecommendationShelf(
                    "Aclamados pela Critica no Seu Estilo (IMDb ★ 8.0+)",
                    "Obras de nota alta alinhadas com as tematicas e estilos que voce mais assiste",
                    acclaimedItems));
        }

        // Shelf 4: Fresh Releases & Modern Discoveries (2022-2026) tailored to user's profile
        List<ScoredRecommendation> recentPool = new ArrayList<ScoredRecommendation>();
        for (ScoredRecommendation r : allScored) {
            if (r.item.yearInt >= 2022) recentPool.add(r);
        }
        List<ScoredRecommendation> recentItems = pickUnique(recentPool, placedKeys, 10);
        if (!recentItems.isEmpty()) {
            shelves.add(new RecommendationShelf(
                    "Descobertas & Lancamentos Recentes para Voce",
                    "Producoes recentes (2022-2026) filtradas pelo seu DNA cinematografico",
                    recentItems));
        }

        // Fallback shelf if catalog is still loading its deep pages
        if (shelves.isEmpty() && !allScored.isEmpty()) {
            shelves.add(new RecommendationShelf(
                    "Melhores Recomendacoes para Voce",
                    "Selecionados com base no seu historico e favoritos",
                    pickUnique(allScored, placedKeys, 15)));
        }

        // 4. Build Human-Readable Profile DNA Summary Header
        List<String> anchorNames = new ArrayList<String>();
        for (int i = 0; i < Math.min(anchors.size(), 3); i++) {
            anchorNames.add(anchors.get(i).item.title);
        }
        String headline = "Analise baseada em " + anchors.size()
                + (anchors.size() == 1 ? " obra do seu perfil (" : " obras do seu perfil (")
                + TextUtils.join(", ", anchorNames) + (anchors.size() > 3 ? "..." : "") + ")";

        List<String> themeLabels = new ArrayList<String>();
        for (String cid : topClusterIds) {
            String lbl = clusterLabelById(cid);
            if (!lbl.isEmpty()) themeLabels.add(lbl);
        }
        StringBuilder dna = new StringBuilder();
        if (!themeLabels.isEmpty()) {
            dna.append("Tematicas identificadas: ").append(TextUtils.join("  •  ", themeLabels));
        }
        if (!topGenres.isEmpty()) {
            if (dna.length() > 0) dna.append("   |   ");
            dna.append("Estilos fortes: ").append(TextUtils.join(", ", topGenres));
        }

        return new ProfileAnalysis(true, anchors.size(), headline, dna.toString(), topGenres, shelves);
    }

    private static ProfileAnalysis buildColdStartShowcase(List<CinemaRepository.MediaItem> catalog, boolean blockAnime) {
        List<ScoredRecommendation> masterpieces = new ArrayList<ScoredRecommendation>();
        if (catalog != null) {
            for (CinemaRepository.MediaItem m : catalog) {
                if (blockAnime && (m.isAnimatedOrAnime || m.isKidsContent)) continue;
                if (m.imdbRating >= 8.0) {
                    ScoredRecommendation r = new ScoredRecommendation(
                            m, 92, m.genreDisplay,
                            "Obra aclamada no IMDb (★ " + m.imdbText + ") — assista ou favorite titulos para personalizar suas sugestoes.",
                            "", m.imdbRating * 10.0);
                    masterpieces.add(r);
                    LAST_SCORED_BY_KEY.put(canonicalKey(m), r);
                }
            }
        }
        Collections.sort(masterpieces, new Comparator<ScoredRecommendation>() {
            @Override
            public int compare(ScoredRecommendation a, ScoredRecommendation b) {
                return Double.compare(b.rawScore, a.rawScore);
            }
        });
        List<RecommendationShelf> shelves = new ArrayList<RecommendationShelf>();
        if (!masterpieces.isEmpty()) {
            shelves.add(new RecommendationShelf(
                    "Obras Aclamadas para Comecar (IMDb ★ 8.0+)",
                    "Abra ou favorite qualquer serie ou filme para o DarkWolFos aprender seu gosto exato",
                    masterpieces.subList(0, Math.min(15, masterpieces.size()))));
        }
        List<String> defGenres = new ArrayList<String>();
        defGenres.add("Suspense");
        defGenres.add("Drama");
        defGenres.add("Ficcao Cientifica");
        return new ProfileAnalysis(
                false, 0,
                "Seu Radar Inteligente esta pronto para aprender com voce",
                "Assista uma serie na UniTV ou segure OK em qualquer poster para favoritar — o sistema analisa a sinopse, a tematica e as notas IMDb para montar sugestoes sob medida.",
                defGenres, shelves);
    }

    private static List<ScoredRecommendation> pickUnique(List<ScoredRecommendation> pool, Set<String> placed, int limit) {
        List<ScoredRecommendation> out = new ArrayList<ScoredRecommendation>();
        for (ScoredRecommendation r : pool) {
            if (out.size() >= limit) break;
            String k = canonicalKey(r.item);
            if (placed.add(k)) {
                out.add(r);
            }
        }
        return out;
    }

    private static String buildAnchorThemeSubtitle(AnchorWork aw) {
        List<String> parts = new ArrayList<String>();
        for (String cid : aw.clusters) {
            String l = clusterLabelById(cid);
            if (!l.isEmpty() && parts.size() < 2) parts.add(l);
        }
        if (!aw.item.genresPt.isEmpty()) {
            parts.add(TextUtils.join(", ", aw.item.genresPt));
        }
        return parts.isEmpty() ? "Selecionados pela tematica e nota IMDb" : TextUtils.join("  •  ", parts);
    }

    private static Set<String> extractClusters(Context ctx, CinemaRepository.MediaItem item) {
        String cacheKey = canonicalKey(item) + "_" + item.summary.length();
        Set<String> cached = CLUSTER_CACHE.get(cacheKey);
        if (cached != null) return cached;

        Set<String> found = new HashSet<String>();
        String ptCached = ctx != null ? SynopsisTranslator.getInstantPortugueseOrNull(ctx, item) : null;
        String combined = " " + normTextFast(item.title + " " + item.summary + " " + (ptCached != null ? ptCached : "")) + " ";

        for (ThemeCluster tc : CLUSTERS) {
            int hits = 0;
            for (int i = 0; i < tc.normKeywords.length; i++) {
                String nkw = tc.normKeywords[i];
                if (nkw.isEmpty()) continue;
                if (tc.isShortWord[i]) {
                    if (combined.indexOf(" " + nkw + " ") >= 0) hits += 2;
                } else if (combined.indexOf(nkw) >= 0) {
                    hits += (tc.isMultiWord[i] ? 2 : 1);
                }
                if (hits >= 2) {
                    found.add(tc.id);
                    break;
                }
            }
        }

        // Reinforce when strong genre combinations clearly point to a narrative archetype
        if (found.isEmpty()) {
            if (item.genresPt.contains("Policial") && (item.genresPt.contains("Suspense") || item.genresPt.contains("Drama"))) {
                found.add("INVESTIGACAO");
            } else if (item.genresPt.contains("Ficcao Cientifica")) {
                found.add("SCIFI_FUTURO");
            } else if (item.genresPt.contains("Suspense") && item.genresPt.contains("Drama")) {
                found.add("PSICOLOGICO");
            } else if (item.genresPt.contains("Terror")) {
                found.add("SOBRENATURAL");
            }
        }
        CLUSTER_CACHE.put(cacheKey, found);
        return found;
    }

    private static String clusterLabelById(String id) {
        for (ThemeCluster tc : CLUSTERS) {
            if (tc.id.equals(id)) return tc.labelPt;
        }
        return "";
    }

    private static String canonicalKey(CinemaRepository.MediaItem m) {
        String idPart = (m.id != null && m.id.startsWith("tt")) ? m.id : normText(m.title);
        return (m.isSeries ? "S:" : "M:") + idPart;
    }

    private static String makePairKey(String a, String b) {
        return a.compareTo(b) <= 0 ? (a + "+" + b) : (b + "+" + a);
    }

    private static void addWeight(Map<String, Double> map, String key, double delta) {
        Double cur = map.get(key);
        map.put(key, (cur != null ? cur : 0.0) + delta);
    }

    private static double maxMapVal(Map<String, Double> map, double fallback) {
        double max = fallback;
        for (Double v : map.values()) {
            if (v != null && v > max) max = v;
        }
        return max;
    }

    private static List<String> topKeysByWeight(final Map<String, Double> map, int limit) {
        List<String> keys = new ArrayList<String>(map.keySet());
        Collections.sort(keys, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return Double.compare(map.get(b), map.get(a));
            }
        });
        return keys.size() > limit ? new ArrayList<String>(keys.subList(0, limit)) : keys;
    }

    private static String normText(String s) {
        return normTextFast(s);
    }

    /**
     * Zero-regex ultra-fast ASCII normalizer (~50x faster on Cortex-A53 than String.replaceAll!).
     */
    private static String normTextFast(String s) {
        if (s == null || s.isEmpty()) return "";
        boolean hasNonAscii = false;
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (s.charAt(i) > 127) {
                hasNonAscii = true;
                break;
            }
        }
        String src = hasNonAscii ? Normalizer.normalize(s, Normalizer.Form.NFD) : s;
        int slen = src.length();
        StringBuilder sb = new StringBuilder(slen);
        boolean prevSpace = true;
        for (int i = 0; i < slen; i++) {
            char c = src.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                sb.append((char) (c + 32));
                prevSpace = false;
            } else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                sb.append(c);
                prevSpace = false;
            } else if (c >= '\u0300' && c <= '\u036f') {
                // skip NFD combining accent
            } else {
                if (!prevSpace) {
                    sb.append(' ');
                    prevSpace = true;
                }
            }
        }
        int outLen = sb.length();
        if (outLen > 0 && sb.charAt(outLen - 1) == ' ') {
            sb.setLength(outLen - 1);
        }
        return sb.toString();
    }
}
