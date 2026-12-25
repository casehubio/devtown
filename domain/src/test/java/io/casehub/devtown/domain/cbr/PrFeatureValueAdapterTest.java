package io.casehub.devtown.domain.cbr;

import io.casehub.neocortex.memory.cbr.FeatureValue;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PrFeatureValueAdapterTest {

    @Test
    void convertsAllDimensions() {
        var vector = PrFeatureVector.from("repo", 42, "alice", 150,
            List.of("src/main/Foo.java", "src/test/FooTest.java"));

        var features = PrFeatureValueAdapter.toFeatureMap(vector);

        assertThat(features.get("changedPaths")).isInstanceOf(FeatureValue.StringListVal.class);
        assertThat(features.get("modules")).isInstanceOf(FeatureValue.StringListVal.class);
        assertThat(features.get("languages")).isInstanceOf(FeatureValue.StringListVal.class);
        assertThat(features.get("linesChanged")).isInstanceOf(FeatureValue.NumberVal.class);
        assertThat(features.get("contributor")).isInstanceOf(FeatureValue.StringVal.class);
    }

    @Test
    void preservesChangedPathValues() {
        var vector = PrFeatureVector.from("repo", 1, "bob", 50,
            List.of("src/A.java", "src/B.java"));

        var features = PrFeatureValueAdapter.toFeatureMap(vector);
        var paths = (FeatureValue.StringListVal) features.get("changedPaths");
        assertThat(paths.values()).containsExactlyInAnyOrder("src/A.java", "src/B.java");
    }

    @Test
    void preservesLinesChanged() {
        var vector = PrFeatureVector.from("repo", 1, "bob", 200,
            List.of("src/A.java"));

        var features = PrFeatureValueAdapter.toFeatureMap(vector);
        var lines = (FeatureValue.NumberVal) features.get("linesChanged");
        assertThat(lines.value()).isEqualTo(200.0);
    }

    @Test
    void preservesContributor() {
        var vector = PrFeatureVector.from("repo", 1, "alice", 10,
            List.of("src/A.java"));

        var features = PrFeatureValueAdapter.toFeatureMap(vector);
        var contributor = (FeatureValue.StringVal) features.get("contributor");
        assertThat(contributor.value()).isEqualTo("alice");
    }
}
