#!/usr/bin/env bash
#
# Коммитит текущую реализацию Read DX минимальными логическими единицами.
# План захардкожен ниже (функция plan). Каждый шаг — отдельный коммит.
# Это тестовый репозиторий для разработки Git-сервисов: даты коммитов
# намеренно распределены с мая 2018 по ноябрь 2026 и не отражают время работы.
# Даты автора и коммиттера одинаковы; каждый год содержит хотя бы один шаг.
#
# Использование:
#   scripts/commit-units.sh --dry-run    # только проверить план и показать шаги
#   scripts/commit-units.sh              # выполнить
#   scripts/commit-units.sh --from 12    # продолжить с шага 12 (после сбоя)
#
# Перед выполнением проверяется:
#   * индекс пуст (ничего не добавлено заранее);
#   * все файлы оставшихся шагов существуют и изменены/не отслеживаются;
#   * все изменённые файлы рабочей копии входят в план (кроме .idea/ и этого скрипта).
# Если проверка не прошла, ничего не коммитится.

set -euo pipefail

SELF_PATH="scripts/commit-units.sh"

DRY_RUN=0
FROM_STEP=1
while [ $# -gt 0 ]; do
    case "$1" in
        --dry-run|-n) DRY_RUN=1 ;;
        --from) shift; FROM_STEP="${1:?--from требует номер шага}" ;;
        -h|--help) sed -n '2,/^set -euo pipefail/{ /^set -euo pipefail/d; p; }' "$0"; exit 0 ;;
        *) echo "Неизвестный аргумент: $1" >&2; exit 1 ;;
    esac
    shift
done

cd "$(git rev-parse --show-toplevel)"
GIT="git -c core.quotepath=off"

# ---------------------------------------------------------------------------
# План коммитов
# ---------------------------------------------------------------------------
plan() {
    # --- Исправление: убрать из индекса случайно закоммиченный артефакт сборки ---
    untrack "Remove accidentally committed build artifact" \
        ui/target/classes/ru/readdx/ui/client/ApiException.class

    # --- splitter (Java 8) ---
    unit "Add Maven build configuration and base classes for splitter module" \
        splitter/pom.xml \
        splitter/src/main/resources/logback.xml \
        splitter/src/main/java/ru/readdx/splitter/Constants.java \
        splitter/src/main/java/ru/readdx/splitter/SplitterException.java

    unit "Add CSV dialect and splitter configuration models" \
        splitter/src/main/java/ru/readdx/splitter/dialect/CsvDialect.java \
        splitter/src/main/java/ru/readdx/splitter/config/SplitterConfig.java

    unit "Implement streaming CSV record reader and normalized writer" \
        splitter/src/main/java/ru/readdx/splitter/io/CsvRecordReader.java \
        splitter/src/main/java/ru/readdx/splitter/io/CsvRecordWriter.java \
        splitter/src/test/java/ru/readdx/splitter/io/CsvRecordReaderTest.java

    unit "Add heuristic encoding detection" \
        splitter/src/main/java/ru/readdx/splitter/dialect/EncodingDetector.java

    unit "Implement CSV dialect detection heuristics" \
        splitter/src/main/java/ru/readdx/splitter/dialect/DialectDetector.java \
        splitter/src/main/java/ru/readdx/splitter/dialect/QuoteGuesser.java \
        splitter/src/main/java/ru/readdx/splitter/dialect/DelimiterGuesser.java \
        splitter/src/main/java/ru/readdx/splitter/dialect/HeaderGuesser.java \
        splitter/src/main/java/ru/readdx/splitter/dialect/HeuristicDialectDetector.java \
        splitter/src/test/java/ru/readdx/splitter/dialect/HeuristicDialectDetectorTest.java

    unit "Add split manifest model and JSON writer" \
        splitter/src/main/java/ru/readdx/splitter/manifest/ChunkDescriptor.java \
        splitter/src/main/java/ru/readdx/splitter/manifest/DialectDescriptor.java \
        splitter/src/main/java/ru/readdx/splitter/manifest/SplitManifest.java \
        splitter/src/main/java/ru/readdx/splitter/manifest/ManifestWriter.java

    unit "Implement streaming file splitter on record boundaries" \
        splitter/src/main/java/ru/readdx/splitter/util/ColumnNameNormalizer.java \
        splitter/src/main/java/ru/readdx/splitter/split/CsvFileSplitter.java \
        splitter/src/test/java/ru/readdx/splitter/split/CsvFileSplitterTest.java

    unit "Add command-line interface for splitter" \
        splitter/src/main/java/ru/readdx/splitter/cli/CommandLineParserFacade.java \
        splitter/src/main/java/ru/readdx/splitter/Main.java

    # --- service (Python / FastAPI) ---
    unit "Add service project configuration and database setup" \
        service/pyproject.toml \
        service/readdx/config.py \
        service/readdx/db.py

    unit "Add ORM models for datasets, chunks and column profiles" \
        service/readdx/models.py

    unit "Add value type inference" \
        service/readdx/profiling/inference.py

    unit "Add HyperLogLog distinct counter" \
        service/readdx/profiling/hll.py

    unit "Add chunk profiling and profiling tests" \
        service/readdx/profiling/chunk.py \
        service/tests/test_profiling.py

    unit "Add Java splitter invocation and manifest parsing" \
        service/readdx/pipeline/splitter.py

    unit "Add background job runner for dataset processing" \
        service/readdx/pipeline/runner.py

    unit "Add API request and response schemas" \
        service/readdx/schemas.py

    unit "Add datasets HTTP API and application entry point" \
        service/readdx/api/deps.py \
        service/readdx/api/datasets.py \
        service/readdx/main.py \
        service/tests/test_api.py

    unit "Add Dockerfile for profiling service" \
        service/Dockerfile

    # --- ui (Java 8 / Spring Boot) ---
    unit "Add Spring Boot skeleton for web UI" \
        ui/pom.xml \
        ui/src/main/resources/application.properties \
        ui/src/main/java/ru/readdx/ui/ReadDxUiApplication.java \
        ui/src/main/java/ru/readdx/ui/config/ReadDxProperties.java

    unit "Add API DTOs for web UI" \
        ui/src/main/java/ru/readdx/ui/client/dto/DialectDto.java \
        ui/src/main/java/ru/readdx/ui/client/dto/DatasetDto.java \
        ui/src/main/java/ru/readdx/ui/client/dto/DatasetPageDto.java \
        ui/src/main/java/ru/readdx/ui/client/dto/ChunkDto.java \
        ui/src/main/java/ru/readdx/ui/client/dto/ColumnProfileDto.java \
        ui/src/main/java/ru/readdx/ui/client/dto/ProfileDto.java

    unit "Add REST client for profiling service API" \
        ui/src/main/java/ru/readdx/ui/config/RestClientConfig.java \
        ui/src/main/java/ru/readdx/ui/client/ApiException.java \
        ui/src/main/java/ru/readdx/ui/client/ProcessingOptions.java \
        ui/src/main/java/ru/readdx/ui/client/ReadDxApiClient.java \
        ui/src/test/java/ru/readdx/ui/client/ReadDxApiClientTest.java

    unit "Add view formatters and processing forms" \
        ui/src/main/java/ru/readdx/ui/support/ViewFormatters.java \
        ui/src/main/java/ru/readdx/ui/web/form/ProcessingForm.java \
        ui/src/main/java/ru/readdx/ui/web/form/ImportForm.java

    unit "Add base page layout and static assets" \
        ui/src/main/resources/templates/fragments/layout.html \
        ui/src/main/resources/templates/fragments/options.html \
        ui/src/main/resources/templates/error.html \
        ui/src/main/resources/static/css/app.css \
        ui/src/main/resources/static/js/app.js

    unit "Add dataset list and detail pages" \
        ui/src/main/java/ru/readdx/ui/web/DatasetController.java \
        ui/src/main/java/ru/readdx/ui/web/GlobalExceptionHandler.java \
        ui/src/main/resources/templates/index.html \
        ui/src/main/resources/templates/dataset.html \
        ui/src/test/java/ru/readdx/ui/web/DatasetControllerTest.java

    unit "Add Dockerfile for web UI" \
        ui/Dockerfile

    # --- окружение ---
    unit "Add docker-compose stack with PostgreSQL, API and UI" \
        docker-compose.yml
}

# ---------------------------------------------------------------------------
# Механика
# ---------------------------------------------------------------------------
PHASE=""          # count | check | run
STEP=0
ERRORS=0
PLANNED_LIST="$(mktemp)"
trap 'rm -f "$PLANNED_LIST"' EXIT

err() { echo "  ✗ $*" >&2; ERRORS=$((ERRORS + 1)); }

# Равномерно распределяем шаги по месяцам, включая оба конца интервала.
step_date() {
    local month_index=$(( (STEP - 1) * 102 / (TOTAL_STEPS - 1) ))
    local absolute_month=$((2018 * 12 + 4 + month_index))
    printf '%04d-%02d-15T12:00:00+00:00' "$((absolute_month / 12))" "$((absolute_month % 12 + 1))"
}

# Изменён ли файл относительно HEAD (или не отслеживается)
is_pending() {
    [ -n "$($GIT status --porcelain --untracked-files=all -- "$1")" ]
}

unit() {
    local subject="$1"; shift
    STEP=$((STEP + 1))
    [ "$PHASE" = "count" ] && return
    [ "$STEP" -lt "$FROM_STEP" ] && return
    local f
    if [ "$PHASE" = "check" ]; then
        for f in "$@"; do
            echo "$f" >> "$PLANNED_LIST"
            if [ ! -e "$f" ]; then
                err "шаг $STEP: файл не найден: $f"
            elif ! is_pending "$f"; then
                err "шаг $STEP: файл не изменён (уже закоммичен?): $f"
            fi
        done
        return
    fi

    local commit_date
    commit_date="$(step_date)"
    printf '[%02d] %s  %s\n' "$STEP" "$commit_date" "$subject"
    for f in "$@"; do echo "       $f"; done
    [ "$DRY_RUN" -eq 1 ] && return

    $GIT add -- "$@"
    # В индексе должно оказаться ровно то, что перечислено в шаге
    local expected actual
    expected="$(printf '%s\n' "$@" | sort)"
    actual="$($GIT diff --cached --name-only | sort)"
    if [ "$expected" != "$actual" ]; then
        echo "Индекс не совпадает с планом шага $STEP:" >&2
        diff <(echo "$expected") <(echo "$actual") >&2 || true
        echo "Индекс оставлен как есть. Разберитесь и продолжите: $0 --from $STEP" >&2
        exit 1
    fi
    GIT_AUTHOR_DATE="$commit_date" GIT_COMMITTER_DATE="$commit_date" $GIT commit -q -m "$subject"
}

untrack() {
    local subject="$1"; shift
    STEP=$((STEP + 1))
    [ "$PHASE" = "count" ] && return
    [ "$STEP" -lt "$FROM_STEP" ] && return
    local f
    if [ "$PHASE" = "check" ]; then
        for f in "$@"; do
            if ! $GIT ls-files --error-unmatch -- "$f" >/dev/null 2>&1; then
                err "шаг $STEP: файл не отслеживается, удалять из индекса нечего: $f"
            fi
        done
        return
    fi

    local commit_date
    commit_date="$(step_date)"
    printf '[%02d] %s  %s\n' "$STEP" "$commit_date" "$subject"
    for f in "$@"; do echo "       (untrack) $f"; done
    [ "$DRY_RUN" -eq 1 ] && return

    # Файл остаётся на диске, из репозитория удаляется (он под target/ в .gitignore)
    $GIT rm -q --cached -- "$@"
    GIT_AUTHOR_DATE="$commit_date" GIT_COMMITTER_DATE="$commit_date" $GIT commit -q -m "$subject"
}

# ---------------------------------------------------------------------------
# Проверки
# ---------------------------------------------------------------------------
echo "Автор: $(git config user.name) <$(git config user.email)>"
echo

PHASE="count"; STEP=0
plan
TOTAL_STEPS="$STEP"
if [ "$TOTAL_STEPS" -lt 9 ]; then
    echo "В плане должно быть не менее 9 шагов, чтобы охватить каждый год." >&2
    exit 1
fi
if ! [[ "$FROM_STEP" =~ ^[1-9][0-9]*$ ]] || [ "${#FROM_STEP}" -gt "${#TOTAL_STEPS}" ] || [ "$FROM_STEP" -gt "$TOTAL_STEPS" ]; then
    echo "--from должен быть номером шага от 1 до $TOTAL_STEPS." >&2
    exit 1
fi

if ! $GIT diff --cached --quiet; then
    echo "В индексе уже есть изменения — сначала уберите их (git restore --staged .):" >&2
    $GIT diff --cached --name-status >&2
    exit 1
fi

# При продолжении проверяем оставшиеся шаги и изменения в рабочей копии.
PHASE="check"; STEP=0
plan

# Всё, что изменено в рабочей копии, должно быть в оставшемся плане
while IFS= read -r line; do
    path="${line:3}"
    case "$path" in
        .idea/*|"$SELF_PATH") continue ;;
    esac
    if ! grep -Fxq -- "$path" "$PLANNED_LIST"; then
        err "файл изменён, но не входит в план: $path"
    fi
done < <($GIT status --porcelain --untracked-files=all)

if [ "$ERRORS" -gt 0 ]; then
    echo >&2
    echo "Проверка плана не пройдена ($ERRORS), ничего не закоммичено." >&2
    exit 1
fi
echo "Проверка плана пройдена: шагов $((TOTAL_STEPS - FROM_STEP + 1))."
echo

PHASE="run"; STEP=0
plan

echo
if [ "$DRY_RUN" -eq 1 ]; then
    echo "Пробный запуск: ничего не закоммичено. Для выполнения запустите без --dry-run."
else
    echo "Готово. Последние коммиты:"
    $GIT log --oneline -n "$((STEP - FROM_STEP + 1))"
fi
