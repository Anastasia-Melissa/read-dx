package ru.readdx.ui.client.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Характеристики одного столбца.
 * <p>
 * Разделы {@code numeric}, {@code datetime} и {@code categorical} заполнены
 * только для подходящего типа столбца, в остальных случаях они {@code null}.
 *
 * @since 1.0
 */
public class ColumnProfileDto {

    private int position;
    private String name;
    private String inferredType;
    private double typeConfidence;
    private Map<String, Long> typeCounts = new LinkedHashMap<String, Long>();
    private long totalCount;
    private Missing missing;
    private Distinct distinct;
    private boolean keyCandidate;
    private Numeric numeric;
    private Datetime datetime;
    private Categorical categorical;

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getInferredType() {
        return inferredType;
    }

    public void setInferredType(String inferredType) {
        this.inferredType = inferredType;
    }

    public double getTypeConfidence() {
        return typeConfidence;
    }

    public void setTypeConfidence(double typeConfidence) {
        this.typeConfidence = typeConfidence;
    }

    public Map<String, Long> getTypeCounts() {
        return typeCounts;
    }

    public void setTypeCounts(Map<String, Long> typeCounts) {
        this.typeCounts = typeCounts;
    }

    public long getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(long totalCount) {
        this.totalCount = totalCount;
    }

    public Missing getMissing() {
        return missing;
    }

    public void setMissing(Missing missing) {
        this.missing = missing;
    }

    public Distinct getDistinct() {
        return distinct;
    }

    public void setDistinct(Distinct distinct) {
        this.distinct = distinct;
    }

    /** В API поле называется {@code is_key_candidate}. */
    @JsonProperty("is_key_candidate")
    public boolean isKeyCandidate() {
        return keyCandidate;
    }

    @JsonProperty("is_key_candidate")
    public void setKeyCandidate(boolean keyCandidate) {
        this.keyCandidate = keyCandidate;
    }

    public Numeric getNumeric() {
        return numeric;
    }

    public void setNumeric(Numeric numeric) {
        this.numeric = numeric;
    }

    public Datetime getDatetime() {
        return datetime;
    }

    public void setDatetime(Datetime datetime) {
        this.datetime = datetime;
    }

    public Categorical getCategorical() {
        return categorical;
    }

    public void setCategorical(Categorical categorical) {
        this.categorical = categorical;
    }

    // ------------------------------------------------------------------ вложенные разделы

    public static class Missing {
        private long count;
        private double ratio;

        public long getCount() {
            return count;
        }

        public void setCount(long count) {
            this.count = count;
        }

        public double getRatio() {
            return ratio;
        }

        public void setRatio(double ratio) {
            this.ratio = ratio;
        }
    }

    public static class Distinct {
        private long count;
        private boolean exact;

        public long getCount() {
            return count;
        }

        public void setCount(long count) {
            this.count = count;
        }

        public boolean isExact() {
            return exact;
        }

        public void setExact(boolean exact) {
            this.exact = exact;
        }
    }

    public static class Numeric {
        private long count;
        private Double min;
        private Double max;
        private Double mean;
        private Double median;
        private Boolean medianExact;
        private Double stddev;

        public long getCount() {
            return count;
        }

        public void setCount(long count) {
            this.count = count;
        }

        public Double getMin() {
            return min;
        }

        public void setMin(Double min) {
            this.min = min;
        }

        public Double getMax() {
            return max;
        }

        public void setMax(Double max) {
            this.max = max;
        }

        public Double getMean() {
            return mean;
        }

        public void setMean(Double mean) {
            this.mean = mean;
        }

        public Double getMedian() {
            return median;
        }

        public void setMedian(Double median) {
            this.median = median;
        }

        public Boolean getMedianExact() {
            return medianExact;
        }

        public void setMedianExact(Boolean medianExact) {
            this.medianExact = medianExact;
        }

        public Double getStddev() {
            return stddev;
        }

        public void setStddev(Double stddev) {
            this.stddev = stddev;
        }
    }

    public static class Datetime {
        private String min;
        private String max;

        public String getMin() {
            return min;
        }

        public void setMin(String min) {
            this.min = min;
        }

        public String getMax() {
            return max;
        }

        public void setMax(String max) {
            this.max = max;
        }
    }

    public static class Categorical {
        private List<TopValue> topValues = new ArrayList<TopValue>();
        private boolean topValuesExact;
        private Length length;

        public List<TopValue> getTopValues() {
            return topValues;
        }

        public void setTopValues(List<TopValue> topValues) {
            this.topValues = topValues;
        }

        public boolean isTopValuesExact() {
            return topValuesExact;
        }

        public void setTopValuesExact(boolean topValuesExact) {
            this.topValuesExact = topValuesExact;
        }

        public Length getLength() {
            return length;
        }

        public void setLength(Length length) {
            this.length = length;
        }

        /** @return наибольшая частота среди top-значений — для масштабирования полос в таблице */
        public long getMaxTopCount() {
            long max = 0;
            for (TopValue value : topValues) {
                max = Math.max(max, value.getCount());
            }
            return max;
        }
    }

    public static class TopValue {
        private String value;
        private long count;

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }

        public long getCount() {
            return count;
        }

        public void setCount(long count) {
            this.count = count;
        }
    }

    public static class Length {
        private Integer min;
        private Integer max;
        private Double mean;
        private List<LengthBucket> histogram = new ArrayList<LengthBucket>();

        public Integer getMin() {
            return min;
        }

        public void setMin(Integer min) {
            this.min = min;
        }

        public Integer getMax() {
            return max;
        }

        public void setMax(Integer max) {
            this.max = max;
        }

        public Double getMean() {
            return mean;
        }

        public void setMean(Double mean) {
            this.mean = mean;
        }

        public List<LengthBucket> getHistogram() {
            return histogram;
        }

        public void setHistogram(List<LengthBucket> histogram) {
            this.histogram = histogram;
        }

        public long getMaxBucketCount() {
            long max = 0;
            for (LengthBucket bucket : histogram) {
                max = Math.max(max, bucket.getCount());
            }
            return max;
        }
    }

    public static class LengthBucket {
        private int from;
        private int to;
        private long count;

        public int getFrom() {
            return from;
        }

        public void setFrom(int from) {
            this.from = from;
        }

        public int getTo() {
            return to;
        }

        public void setTo(int to) {
            this.to = to;
        }

        public long getCount() {
            return count;
        }

        public void setCount(long count) {
            this.count = count;
        }
    }
}
