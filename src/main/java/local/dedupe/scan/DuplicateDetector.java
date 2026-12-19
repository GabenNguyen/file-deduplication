package local.dedupe.scan;

import local.dedupe.cli.CliArguments;
import local.dedupe.error.HashException;
import local.dedupe.hash.FileHasher;
import local.dedupe.hash.HashOperation;
import local.dedupe.model.DuplicateScanResult;
import local.dedupe.model.ExactCopyGroup;
import local.dedupe.model.FileEntry;
import local.dedupe.model.FileIndex;
import local.dedupe.model.ReviewCandidateGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.LinkedHashMap;
import java.nio.file.Path;

public final class DuplicateDetector {

  // temporary container during detection process
  private record DetectionResults(List<ExactCopyGroup> exactCopyGroups, List<ReviewCandidateGroup> reviewGroups) {
  };

  private final FileHasher fileHasher;

  public DuplicateDetector(FileHasher fileHasher) {
    this.fileHasher = fileHasher;
  }

  public DuplicateScanResult findDuplicates(CliArguments args, FileIndex fileIndex) {
    DetectionResults results = new DetectionResults(new ArrayList<>(), new ArrayList<>());

    try (ExecutorService workerPool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (Map.Entry<Long, List<FileEntry>> sizeGroup : fileIndex.getCandidateGroups()) {
        long fileSizeBytes = sizeGroup.getKey();

        List<Path> filePaths = sizeGroup.getValue().stream().map(entry -> args.rootDir().resolve(entry.relativePath()))
            .toList();

        Map<String, List<Path>> edgeGroups = groupFileByHash(filePaths, fileHasher::hashEdge, workerPool);

        for (Map.Entry<String, List<Path>> edgeGroup : edgeGroups.entrySet()) {
          processSameEdgeHash(edgeGroup, fileSizeBytes, results, workerPool);
        }
      }
    }

    return new DuplicateScanResult(results.exactCopyGroups(), results.reviewGroups());

  }

  // use full hash to process the files with same edge hash
  private void processSameEdgeHash(Map.Entry<String, List<Path>> edgeGroup, long fileSizeBytes,
      DetectionResults results, ExecutorService workerPool) {

    String edgeHash = edgeGroup.getKey();
    List<Path> filePaths = edgeGroup.getValue();

    Map<String, List<Path>> fullHashGroups = groupFileByHash(filePaths, fileHasher::hashFull, workerPool);

    // check for exact copies
    for (Map.Entry<String, List<Path>> fullHashGroup : fullHashGroups.entrySet()) {
      if (fullHashGroup.getValue().size() > 1) {
        results.exactCopyGroups()
            .add(new ExactCopyGroup(fullHashGroup.getKey(), fileSizeBytes, fullHashGroup.getValue()));
      }
    }

    // how many different groups exist in total?
    if (fullHashGroups.size() > 1) {
      results.reviewGroups().add(new ReviewCandidateGroup(edgeHash, fileSizeBytes, filePaths));
    }

  }

  private Map<String, List<Path>> groupFileByHash(List<Path> paths, HashOperation operation,
      ExecutorService workerPool) {

    List<Future<Map.Entry<String, Path>>> pendingResults = new ArrayList<>();

    for (Path path : paths) {
      pendingResults.add(workerPool.submit(() -> Map.entry(operation.apply(path), path)));
    }

    Map<String, List<Path>> grouped = new LinkedHashMap<>();

    for (Future<Map.Entry<String, Path>> task : pendingResults) {
      Map.Entry<String, Path> result = awaitHashResult(task);

      grouped.computeIfAbsent(result.getKey(), key -> new ArrayList<>()).add(result.getValue());
    }

    return grouped;
  }

  // return the result or throw exception
  private <T> T awaitHashResult(Future<T> task) {
    try {
      return task.get();
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      throw new HashException("hashing was interrupted", error);
    } catch (ExecutionException error) {
      throw new HashException("hashing failed", error.getCause());
    }
  }
}
