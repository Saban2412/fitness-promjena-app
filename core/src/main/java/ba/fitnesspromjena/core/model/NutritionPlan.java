package ba.fitnesspromjena.core.model;

import java.time.Instant;

public record NutritionPlan(long id, String name, int sizeBytes, Instant uploadedAt) {
    @Override public String toString() { return "NutritionPlan[id=" + id + "]"; }
}
