# Dedupe

A dependency-free Java 21 command-line tool for finding exact duplicate files and tidying a folder safely. Dedupe previews every change before touching disk, files one original per duplicate group by type and month, quarantines extra copies, and records each step so a single command can undo the run.

| Property    | Value                                         |
| ----------- | --------------------------------------------- |
| Runtime     | Java 21 or newer                              |
| Build       | Maven 3 (`pom.xml`), no external dependencies |
| Entry point | `local.dedupe.app.Dedupe`                     |
| Modes       | `DRY_RUN` (default), `APPLY`, `UNDO`          |
| Status      | Slices 1–5 complete                           |

## Contents

- [Features](#features)
- [Quick start](#quick-start)
- [CLI reference](#cli-reference)
- [How it works](#how-it-works)
- [Undo log and recovery](#undo-log-and-recovery)
- [Safety guarantees and limitations](#safety-guarantees-and-limitations)
- [Project structure](#project-structure)
- [Building and testing](#building-and-testing)
- [Development history](#development-history)
- [Companion documentation](#companion-documentation)
- [Collaboration](#collaboration)

## Features

- **Preview first.** Dry run is the default. Reports exact copies, near candidates and the full move plan without modifying files.
- **Two-phase SHA-256 detection.** Groups by byte size, filters candidates with a 64 KiB edge hash, then confirms matches with a full SHA-256 digest. Hashing runs concurrently on virtual threads.
- **Deterministic planning.** Keeps the oldest copy (breaking ties by shorter path, then name order), sorts kept and unique files into `type/<Category>/date/YYYY-MM/`, and moves exact duplicates into `quarantine/`.
- **Collision-safe destinations.** Reserved names and `_1`, `_2`, ... suffixes prevent planned moves from overwriting each other or existing files.
- **Explicit approval.** `--apply` prints the plan and asks `Apply this plan? [y/N]` before moving anything; `--yes` skips the prompt for automation.
- **Exact undo.** A hidden `.dedupe-undo` log records every move and every folder created. `--undo` replays it backwards and removes only the empty folders this tool created, leaving hand-made folders intact.
- **Zero dependencies.** Only the JDK is used: NIO.2, `MessageDigest`, `Base64` and virtual threads.

## Quick start

```bash
mvn -q compile

# 1. Preview findings and the move plan (nothing is changed)
java -cp target/classes local.dedupe.app.Dedupe --dir /path/to/folder

# 2. Apply the plan after reviewing it (prompts for confirmation)
java -cp target/classes local.dedupe.app.Dedupe --dir /path/to/folder --apply

# 3. Restore the folder to its pre-apply state
java -cp target/classes local.dedupe.app.Dedupe --dir /path/to/folder --undo
```

For scripts and unattended runs, add `--yes`:

```bash
java -cp target/classes local.dedupe.app.Dedupe --dir /path/to/folder --apply --yes
```

A successful apply ends with `Moved N file(s). Run --undo to restore.`; a successful undo ends with `Restored N file(s).`. Expected failures print `error: <message>` to stderr and exit with code `2`.

## CLI reference

| Flag           | Short | Default           | Description                                                                                |
| -------------- | ----- | ----------------- | ------------------------------------------------------------------------------------------ |
| `--dir PATH`   | `-d`  | current directory | Root folder to scan; normalised to an absolute path and validated as a directory           |
| `--min-size N` | `-ms` | `0`               | Ignore files smaller than `N` bytes; optional `KB`, `MB` or `GB` suffix (case-insensitive) |
| `--apply`      | `-a`  | off               | Execute the move plan after confirmation                                                   |
| `--undo`       | `-u`  | off               | Reverse the last apply using `.dedupe-undo`; skips scanning and planning                   |
| `--yes`        | `-y`  | off               | Skip the apply confirmation prompt                                                         |

`RunMode` is `DRY_RUN` unless `--apply` or `--undo` is supplied. Flags are parsed by `CliParser` into the immutable `CliArguments` record; unknown or malformed flags raise `UsageException`.

## How it works

The application is a linear pipeline assembled once in `Dedupe.main` and executed in `Dedupe.run`:

```
args -> CliParser -> CliArguments
                       |
          +------------+------------+
          |                         |
       DRY_RUN / APPLY            UNDO
          |                         |
   NioFileScanner +            FileMover.undoMoves
   DefaultFileFilter                 |
          |                    .dedupe-undo
      FileIndex                      |
          |                    restore files,
   DuplicateDetector +         delete created
   Sha256FileHasher            empty folders
          |
   DuplicateScanResult -> DuplicateScanReporter
          |
      MovePlanner -> MovePlan -> MovePlanReporter
          |
   confirmation (--yes bypasses)
          |
   FileMover -> disk + .dedupe-undo
```

1. **Scan.** `NioFileScanner` walks the tree with `ScannerVisitor`. `DefaultFileFilter` accepts the root and other directories, and skips symbolic links, names beginning with `.`, directories named `type` and `quarantine`, and files below `--min-size`. Each collected `FileEntry` holds the root-relative path, size and last-modified time. `FileIndex` pre-computes same-size candidate groups, ordered largest first.
2. **Detect.** `DuplicateDetector` submits hashing tasks to a virtual thread pool. `Sha256FileHasher` first hashes the edges (first and last 64 KiB; whole file when at most 128 KiB) of each same-size group, then computes a full SHA-256 only for files sharing an edge hash. Matching full digests form `ExactCopyGroup`s; edge groups that split into several full-hash groups produce a `ReviewCandidateGroup` for human review only.
3. **Plan.** `MovePlanner` picks one keeper per exact-copy group: oldest `modifiedTimeMillis`, then shortest path string, then lexicographic order. Kept and unique files are placed under `type/<Category>/date/YYYY-MM/<filename>`; other members of an exact-copy group go to `quarantine/<filename>`. Extension categories are `Images`, `Videos`, `Documents`, `Archives` and `Other`. `availablePathFor` appends `_1`, `_2`, ... until a destination is free both in the plan and on disk.
4. **Apply.** After confirmation, `FileMover.moveFiles` preflights the entire plan, creates missing parent folders, moves each file with `Files.move` (never `REPLACE_EXISTING`), and appends one log line per completed action.

## Undo log and recovery

The hidden file `.dedupe-undo` in the scanned root is an append-only UTF-8 log. Paths are Base64-encoded so spaces, tabs and non-ASCII filenames cannot break the line format. Two record kinds exist:

| Marker | Fields                                           | Meaning                          |
| ------ | ------------------------------------------------ | -------------------------------- |
| `M`    | `M<TAB>base64(originalPath)<TAB>base64(newPath)` | One completed file move          |
| `D`    | `D<TAB>base64(createdFolder)`                    | One folder created by this apply |

Steps are logged in execution order and replayed in reverse by `--undo`. Each `M` step moves the file back; each `D` step deletes the folder only if it is empty. `--undo` first preflights that every moved file still exists and each original path is free, so it never overwrites a file added afterwards. If an undo fails partway, the remaining steps are written back atomically (temporary file plus `ATOMIC_MOVE`, with a `REPLACE_EXISTING` fallback), so `--undo` can be retried. Once all steps complete, the log is deleted.

A second `--apply` is refused while `.dedupe-undo` exists (`last move has not been undone; run --undo first`) so undo history is never overwritten.

## Safety guarantees and limitations

**Guarantees**

- Dry run by default; the full plan is printed before any move.
- Confirmation prompt before apply unless `--yes` is given.
- Full preflight: paths stay inside the root, sources are regular files, destinations are free, and no source or destination appears twice.
- No overwrites and no deletions of files; near candidates are never moved.
- Partial apply or undo failures remain recoverable through the log.
- Managed output folders (`type/`, `quarantine/`) are skipped on re-scan, making repeated runs idempotent.

**Known limitations**

- Deleting `.dedupe-undo` by hand after an apply makes that run irreversible.
- Files modified or removed between scanning, hashing and moving are not tracked with file identity (TOCTOU); a changed file simply fails to match or raises `HashException`.
- Cross-device moves (`EXDEV`) are not handled with a copy fallback; they raise `MoveFailedException` and remain undoable for steps already completed.
- Date folders use `ZoneId.systemDefault()`, so the same file may be filed under a different month on a machine in another time zone.
- A process killed between `Files.move` and its log append can leave one moved file unrecorded.
- `DryRunReport`, `Report` and the empty `src/main/java/local/dedupe/test/Slice1Test.java` are unused leftovers from slice 1; `CliParser.help()` still references `java -cp out`.

## Project structure

```
src/main/java/local/dedupe/
  app/      Dedupe (front door), DedupeServices, ScanStage, ReportStage
  cli/      ArgumentsParser, CliParser, CliArguments, RunMode
  error/    DedupeException, UsageException, ScanException, HashException,
            MoveFailedException
  hash/     FileHasher, HashOperation, Sha256FileHasher
  model/    FileEntry, FileIndex, ScanSummary, DuplicateScanResult,
            ExactCopyGroup, ReviewCandidateGroup
  plan/     MovePlanner, MovePlan, PlannedMove, FileMover
  report/   Report, DryRunReport, ScanReporter, DuplicateScanReporter,
            PlanReporter, MovePlanReporter
  scan/     FileFilter, DefaultFileFilter, FileScanner, NioFileScanner,
            ScannerVisitor, DuplicateDetector
src/test/java/local/dedupe/test/
  Slice1CliScanTest, Slice2DuplicateTest, Slice3MovePlanningTest,
  FileMoverTest, Slice5ApplyAndUndoTest
```

## Building and testing

Compile with Maven:

```bash
mvn -q compile
```

The self-checks are plain Java classes with `main` methods and explicit assertions, so no test framework is required. Compile and run them with:

```bash
javac -d target/test-classes -cp target/classes src/test/java/local/dedupe/test/*.java
for test in Slice1CliScanTest Slice2DuplicateTest Slice3MovePlanningTest FileMoverTest Slice5ApplyAndUndoTest; do
  java -cp target/classes:target/test-classes local.dedupe.test."$test" || exit 1
done
```

All five classes run 15 checks covering CLI parsing and filtering, hashing and detection, planning and reporting, apply/undo, and confirmation/persistent cleanup. Each test creates its own temporary directory and cleans it up in a `finally` block.

To try the tool without touching real files, create a small folder with two identical pairs and two unique files, run the preview, then `--apply --yes` and `--undo`, comparing `find <folder> -type f | sort` at each step.

## Development history

Built incrementally across five slices, each committed separately with one-line `type: subject` messages:

| Slice | Delivered                                                                                  |
| ----- | ------------------------------------------------------------------------------------------ |
| 1     | CLI parsing, core value types, file filter, NIO scanning, size index and dry-run preview   |
| 2     | SHA-256 edge/full hashing, concurrent duplicate detection and reporters                    |
| 3     | Move planning, move-plan reporting and application wiring                                  |
| 4     | Move execution, append-only undo log, confirmation deferred, managed-folder skip on rescan |
| 5     | Apply confirmation (`--yes`), and exact created-folder recording and cleanup on undo       |

## Companion documentation

Two review artifacts were produced alongside the code and are stored in `~/Documents`:

- `dedupe_interview_QnA.pdf` — 48 senior tech lead project-review questions and answers covering architecture, algorithms, safety, testing, scaling and roadmap.
- `dedupe_data_flow.png` — a visual data-flow diagram from CLI input to disk output and back through the undo log.

## Collaboration

This project was developed in collaboration with the **Hy4.1 flash** model (via OpenCode). The collaboration covered incremental design across slices 1–5, Java implementation, plain-language naming and documentation, assert-based self-checks and commit hygiene.
