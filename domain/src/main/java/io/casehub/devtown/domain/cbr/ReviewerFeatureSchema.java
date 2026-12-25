package io.casehub.devtown.domain.cbr;

import io.casehub.neocortex.memory.cbr.CbrRecordSchema;
import io.casehub.neocortex.memory.cbr.FeatureField;

import java.util.Map;

public final class ReviewerFeatureSchema {

    public static final CbrRecordSchema SCHEMA = CbrRecordSchema.of("pr-review",
        new FeatureField.CategoricalList("changedPaths"),
        new FeatureField.CategoricalList("modules"),
        new FeatureField.CategoricalList("languages"),
        new FeatureField.Numeric("linesChanged", 0, 10_000),
        new FeatureField.Categorical("contributor")
    );

    public static final Map<String, Double> DEFAULT_WEIGHTS = Map.of(
        "changedPaths", 0.3,
        "modules", 0.3,
        "languages", 0.1,
        "linesChanged", 0.2,
        "contributor", 0.1
    );

    private ReviewerFeatureSchema() {}
}
