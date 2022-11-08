"""Вызов модуля сегментации на Java и чтение его манифеста."""

from __future__ import annotations

import json
import shlex
import subprocess
from dataclasses import dataclass
from pathlib import Path

# Сколько последних строк stderr показывать в сообщении об ошибке
_STDERR_TAIL_LINES = 15


class SplitterError(RuntimeError):
    pass


@dataclass(frozen=True)
class SplitOptions:
    chunk_size_mb: int
    encoding: str | None = None
    delimiter: str | None = None
    has_header: bool | None = None


@dataclass(frozen=True)
class ManifestChunk:
    index: int
    path: Path
    first_row: int
    row_count: int
    byte_size: int


@dataclass(frozen=True)
class Manifest:
    encoding: str
    delimiter: str
    quote_char: str
    escape_char: str
    has_header: bool
    columns: list[str]
    chunk_has_header: bool
    total_rows: int
    irregular_rows: int
    unterminated_quotes: int
    elapsed_millis: int
    chunks: list[ManifestChunk]

    @classmethod
    def load(cls, path: Path) -> Manifest:
        data = json.loads(path.read_text(encoding="utf-8"))
        version = data.get("formatVersion")
        if version != 1:
            raise SplitterError(f"Неподдерживаемая версия манифеста: {version}")
        if data.get("chunkEncoding", "UTF-8").upper() != "UTF-8":
            raise SplitterError("Фрагменты должны быть в кодировке UTF-8")
        dialect = data["dialect"]
        base = path.parent
        return cls(
            encoding=dialect["encoding"],
            delimiter=dialect["delimiter"],
            quote_char=dialect["quoteChar"],
            escape_char=dialect["escapeChar"],
            has_header=bool(dialect["hasHeader"]),
            columns=list(data["columns"]),
            chunk_has_header=bool(data["chunkHasHeader"]),
            total_rows=int(data["totalRows"]),
            irregular_rows=int(data["irregularRows"]),
            unterminated_quotes=int(data.get("unterminatedQuotes", 0)),
            elapsed_millis=int(data["elapsedMillis"]),
            chunks=[
                ManifestChunk(
                    index=int(c["index"]),
                    path=base / c["file"],
                    first_row=int(c["firstRow"]),
                    row_count=int(c["rowCount"]),
                    byte_size=int(c["byteSize"]),
                )
                for c in data["chunks"]
            ],
        )


def build_command(
    java_bin: str, java_opts: str, jar: Path, source: Path, output_dir: Path, options: SplitOptions
) -> list[str]:
    command = [java_bin, *shlex.split(java_opts), "-jar", str(jar)]
    command += ["--input", str(source), "--output", str(output_dir)]
    command += ["--chunk-size-mb", str(options.chunk_size_mb)]
    if options.encoding:
        command += ["--encoding", options.encoding]
    if options.delimiter:
        command += ["--delimiter", "tab" if options.delimiter == "\t" else options.delimiter]
    if options.has_header is True:
        command.append("--header")
    elif options.has_header is False:
        command.append("--no-header")
    return command


def run_splitter(
    *, java_bin: str, java_opts: str, jar: Path, source: Path, output_dir: Path, options: SplitOptions
) -> Manifest:
    """Запускает сегментацию и возвращает разобранный манифест.

    Выходной каталог должен отсутствовать или быть пустым.
    """
    if not jar.is_file():
        raise SplitterError(f"Не найден модуль сегментации: {jar}. Соберите его: mvn -f splitter/pom.xml package")

    command = build_command(java_bin, java_opts, jar, source, output_dir, options)
    try:
        completed = subprocess.run(command, capture_output=True, text=True, encoding="utf-8", check=False)
    except FileNotFoundError as exc:
        raise SplitterError(f"Не удалось запустить Java ({java_bin}): {exc}") from exc

    if completed.returncode != 0:
        tail = "\n".join(completed.stderr.strip().splitlines()[-_STDERR_TAIL_LINES:])
        raise SplitterError(f"Сегментация завершилась с кодом {completed.returncode}:\n{tail}")

    lines = completed.stdout.strip().splitlines()
    if not lines:
        raise SplitterError("Модуль сегментации не вернул путь к манифесту")
    return Manifest.load(Path(lines[-1]))
