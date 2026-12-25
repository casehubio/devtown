package io.casehub.devtown.domain.cbr;

import io.casehub.neocortex.memory.cbr.CbrSimilarityScorer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CbrSimilarityScorerEquivalenceTest {

    @Test
    void identicalVectorsScoreOne() {
        var a = PrFeatureVector.from("repo", 1, "alice", 100,
            List.of("src/Foo.java", "src/Bar.java"));

        var aFeatures = PrFeatureValueAdapter.toFeatureMap(a);
        double score = CbrSimilarityScorer.score(
            aFeatures, aFeatures, ReviewerFeatureSchema.DEFAULT_WEIGHTS, ReviewerFeatureSchema.SCHEMA);

        assertThat(score).isCloseTo(1.0, within(0.01));
    }

    @Test
    void disjointVectorsScoreLow() {
        var a = PrFeatureVector.from("repo", 1, "alice", 100,
            List.of("src/Foo.java"));
        var b = PrFeatureVector.from("repo", 2, "bob", 500,
            List.of("test/Bar.java"));

        var aFeatures = PrFeatureValueAdapter.toFeatureMap(a);
        var bFeatures = PrFeatureValueAdapter.toFeatureMap(b);
        double score = CbrSimilarityScorer.score(
            aFeatures, bFeatures, ReviewerFeatureSchema.DEFAULT_WEIGHTS, ReviewerFeatureSchema.SCHEMA);

        assertThat(score).isLessThan(0.7);
    }

    @Test
    void partialOverlapScoresMiddle() {
        var a = PrFeatureVector.from("repo", 1, "alice", 100,
            List.of("src/Foo.java", "src/Bar.java"));
        var b = PrFeatureVector.from("repo", 2, "alice", 120,
            List.of("src/Foo.java", "src/Baz.java"));

        var aFeatures = PrFeatureValueAdapter.toFeatureMap(a);
        var bFeatures = PrFeatureValueAdapter.toFeatureMap(b);
        double newScore = CbrSimilarityScorer.score(
            aFeatures, bFeatures, ReviewerFeatureSchema.DEFAULT_WEIGHTS, ReviewerFeatureSchema.SCHEMA);

        assertThat(newScore).isBetween(0.3, 0.9);
    }

    @Test
    void matchesWeightedJaccardForPartialOverlap() {
        var a = PrFeatureVector.from("repo", 1, "alice", 100,
            List.of("src/Foo.java", "src/Bar.java"));
        var b = PrFeatureVector.from("repo", 2, "alice", 120,
            List.of("src/Foo.java", "src/Baz.java"));

        var oldMetric = new WeightedJaccardSimilarity(0.3, 0.3, 0.1, 0.2, 0.1);
        double oldScore = oldMetric.compute(a, b).score();

        var aFeatures = PrFeatureValueAdapter.toFeatureMap(a);
        var bFeatures = PrFeatureValueAdapter.toFeatureMap(b);
        double newScore = CbrSimilarityScorer.score(
            aFeatures, bFeatures, ReviewerFeatureSchema.DEFAULT_WEIGHTS, ReviewerFeatureSchema.SCHEMA);

        assertThat(newScore).isCloseTo(oldScore, within(0.15));
    }
}
