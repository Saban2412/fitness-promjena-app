package ba.fitnesspromjena.core.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class Measurements {
    private Measurements() {}

    public record Input(LocalDate date, BigDecimal weightKg, BigDecimal chestCm, BigDecimal waistCm,
                        BigDecimal hipsCm, BigDecimal armCm, BigDecimal thighCm) {
        public void validate(LocalDate today) {
            if (date == null || date.isAfter(today) || date.getYear() < 1900) throw new IllegalArgumentException();
            boolean any = false;
            for (Metric metric : Metric.values()) {
                var value = metric.read.apply(this);
                if (value == null) continue;
                any = true;
                boolean kg = metric == Metric.WEIGHT;
                if (value.signum() <= 0 || value.compareTo(BigDecimal.valueOf(400)) > 0
                        || kg && value.compareTo(BigDecimal.valueOf(20)) < 0
                        || value.stripTrailingZeros().scale() > (kg ? 2 : 1)) throw new IllegalArgumentException();
            }
            if (!any) throw new IllegalArgumentException();
        }

        @Override public String toString() { return "Measurement[redacted]"; }
    }

    public record Entry(Input data, String source) {}
    public record Point(LocalDate date, BigDecimal value) {}
    public record Series(String key, String label, String unit, List<Point> points, BigDecimal change) {}
    public record Report(LocalDate today, List<Entry> history, List<Series> metrics) {}

    public enum Metric {
        WEIGHT("weightKg","Težina",Input::weightKg),
        CHEST("chestCm","Prsa",Input::chestCm),
        WAIST("waistCm","Struk",Input::waistCm),
        HIPS("hipsCm","Kukovi",Input::hipsCm),
        ARM("armCm","Nadlaktica",Input::armCm),
        THIGH("thighCm","Natkoljenica",Input::thighCm);

        public final String key;
        public final String label;
        public final Function<Input,BigDecimal> read;

        Metric(String key, String label, Function<Input,BigDecimal> read) {
            this.key = key;
            this.label = label;
            this.read = read;
        }

        public String unit() { return this == WEIGHT ? "kg" : "cm"; }

        // Input ordered newest date first, most recent insertion first within a date.
        private Series series(List<Entry> history) {
            Map<LocalDate,Point> daily = new LinkedHashMap<>();
            for (var row : history) {
                var value = read.apply(row.data());
                var date = row.data().date();
                if (value != null) daily.putIfAbsent(date, new Point(date, value));
            }
            var points = List.copyOf(daily.values());
            var change = points.size() < 2 ? null : points.get(0).value().subtract(points.get(1).value());
            return new Series(key, label, unit(), points, change);
        }
    }

    public static Report report(LocalDate today, List<Entry> history) {
        return new Report(today, List.copyOf(history), Arrays.stream(Metric.values())
                .map(metric -> metric.series(history)).toList());
    }
}
