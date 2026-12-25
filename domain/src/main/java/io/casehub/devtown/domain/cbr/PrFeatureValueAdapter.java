package io.casehub.devtown.domain.cbr;

import io.casehub.neocortex.memory.cbr.FeatureValue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PrFeatureValueAdapter {

    public static Map<String, FeatureValue> toFeatureMap(PrFeatureVector vector) {
        var map = new LinkedHashMap<String, FeatureValue>();
        map.put("changedPaths", FeatureValue.stringList(List.copyOf(vector.changedPaths())));
        map.put("modules", FeatureValue.stringList(List.copyOf(vector.modules())));
        map.put("languages", FeatureValue.stringList(List.copyOf(vector.languages())));
        map.put("linesChanged", FeatureValue.number(vector.linesChanged()));
        map.put("contributor", FeatureValue.string(vector.contributor()));
        return map;
    }

    private PrFeatureValueAdapter() {}
}
