package ru.readdx.ui.support;

import org.springframework.stereotype.Component;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Форматирование значений для шаблонов Thymeleaf.
 * Доступен в шаблонах как {@code ${@fmt.bytes(...)}}.
 *
 * @since 1.0
 */
@Component("fmt")
public class ViewFormatters {

    private static final Locale RU = new Locale("ru", "RU");
    private static final String[] SIZE_UNITS = {"Б", "КБ", "МБ", "ГБ", "ТБ"};
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    private static final Map<String, String> STATUS_LABELS;
    private static final Map<String, String> STATUS_BADGES;
    private static final Map<String, String> TYPE_LABELS;

    static {
        Map<String, String> labels = new HashMap<String, String>();
        labels.put("pending", "В очереди");
        labels.put("splitting", "Сегментация");
        labels.put("profiling", "Профилирование");
        labels.put("completed", "Готово");
        labels.put("failed", "Ошибка");
        STATUS_LABELS = Collections.unmodifiableMap(labels);

        Map<String, String> badges = new HashMap<String, String>();
        badges.put("pending", "badge-secondary");
        badges.put("splitting", "badge-info");
        badges.put("profiling", "badge-info");
        badges.put("completed", "badge-success");
        badges.put("failed", "badge-danger");
        STATUS_BADGES = Collections.unmodifiableMap(badges);

        Map<String, String> types = new HashMap<String, String>();
        types.put("integer", "целочисленный");
        types.put("float", "вещественный");
        types.put("datetime", "дата и время");
        types.put("boolean", "логический");
        types.put("string", "строковый");
        types.put("unknown", "не определён");
        TYPE_LABELS = Collections.unmodifiableMap(types);
    }

    private final ZoneId zone = ZoneId.systemDefault();

    /** Размер в байтах в удобочитаемом виде: «1,5 ГБ». */
    public String bytes(Long value) {
        if (value == null) {
            return "—";
        }
        double size = value;
        int unit = 0;
        while (size >= 1024 && unit < SIZE_UNITS.length - 1) {
            size /= 1024;
            unit++;
        }
        return unit == 0 ? value + " " + SIZE_UNITS[0] : decimal(size, 1) + " " + SIZE_UNITS[unit];
    }

    /** Целое число с разделителями разрядов: «1 234 567». */
    public String number(Long value) {
        if (value == null) {
            return "—";
        }
        return new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(RU)).format(value);
    }

    /** Вещественное число: до 4 знаков после запятой, очень большие/малые — в экспоненциальной записи. */
    public String real(Double value) {
        if (value == null) {
            return "—";
        }
        double abs = Math.abs(value);
        if (abs != 0 && (abs >= 1e12 || abs < 1e-4)) {
            return String.format(Locale.ROOT, "%.4e", value);
        }
        return new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(RU)).format(value);
    }

    /** Доля в процентах: 0.1234 → «12,3 %». */
    public String percent(Double ratio) {
        if (ratio == null) {
            return "—";
        }
        return decimal(ratio * 100, 1) + " %";
    }

    /** Ширина полосы в процентах (для CSS), не меньше 1 %, если значение ненулевое. */
    public long barWidth(long value, long max) {
        if (max <= 0 || value <= 0) {
            return 0;
        }
        return Math.max(1, Math.round(100.0 * value / max));
    }

    public String duration(Long millis) {
        if (millis == null) {
            return "—";
        }
        if (millis < 1000) {
            return millis + " мс";
        }
        long seconds = millis / 1000;
        if (seconds < 60) {
            return decimal(millis / 1000.0, 1) + " с";
        }
        return (seconds / 60) + " мин " + (seconds % 60) + " с";
    }

    public String dateTime(OffsetDateTime value) {
        if (value == null) {
            return "—";
        }
        return value.atZoneSameInstant(zone).format(DATE_TIME);
    }

    public String statusLabel(String status) {
        String label = STATUS_LABELS.get(status);
        return label != null ? label : status;
    }

    public String statusBadge(String status) {
        String badge = STATUS_BADGES.get(status);
        return badge != null ? badge : "badge-light";
    }

    public String typeLabel(String type) {
        String label = TYPE_LABELS.get(type);
        return label != null ? label : type;
    }

    /** Отображение служебных символов формата: табуляция, пробел и т.п. */
    public String symbol(String value) {
        if (value == null) {
            return "—";
        }
        if ("\t".equals(value)) {
            return "табуляция (\\t)";
        }
        if (" ".equals(value)) {
            return "пробел";
        }
        return "«" + value + "»";
    }

    /** Пустая строка в списке частых значений должна быть видна. */
    public String value(String value) {
        if (value == null) {
            return "∅";
        }
        if (value.isEmpty()) {
            return "(пустая строка)";
        }
        return value.length() > 120 ? value.substring(0, 120) + "…" : value;
    }

    private static String decimal(double value, int digits) {
        StringBuilder pattern = new StringBuilder("#,##0");
        if (digits > 0) {
            pattern.append('.');
            for (int i = 0; i < digits; i++) {
                pattern.append('#');
            }
        }
        return new DecimalFormat(pattern.toString(), DecimalFormatSymbols.getInstance(RU)).format(value);
    }
}
