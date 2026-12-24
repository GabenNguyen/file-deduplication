package local.dedupe.model;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// store and organise the scanned files
public class FileIndex {
  private final int collectedFileCount; // how many files have been collected during the scan
  private final int skippedFileCount; // might skip hidden files
  private final int scannedFileCount;
  private final int groupByFileSizeCount;
  private final List<FileEntry> scannedFiles;
  private final List<Map.Entry<Long, List<FileEntry>>> candidateGroups;

  public FileIndex(List<FileEntry> fileEntries, int scannedFileCount, int skippedFileCount) {
    Map<Long, List<FileEntry>> groupsByFileSize = fileEntries.stream()
        .collect(Collectors.groupingBy(FileEntry::fileSize));

    this.collectedFileCount = fileEntries.size();
    this.scannedFileCount = scannedFileCount;
    this.skippedFileCount = skippedFileCount;
    this.groupByFileSizeCount = groupsByFileSize.size();
    this.scannedFiles = List.copyOf(fileEntries);
    // candidate groups are the list containing two files with the same file size
    // ordered from large to small size
    this.candidateGroups = groupsByFileSize.entrySet().stream().filter(group -> group.getValue().size() > 1)
        .sorted(Comparator.comparingLong((Map.Entry<Long, List<FileEntry>> group) -> group.getKey()).reversed())
        .map(group -> Map.entry(group.getKey(), List.copyOf(group.getValue()))).toList();

  }

  public List<Map.Entry<Long, List<FileEntry>>> getCandidateGroups() {
    return candidateGroups;
  }

  public List<FileEntry> getScannedFiles() {
    return scannedFiles;
  }

  public ScanSummary summariseScanResult() {
    int candidateFileCount = candidateGroups.stream().mapToInt(group -> group.getValue().size()).sum();

    return new ScanSummary(collectedFileCount, skippedFileCount, scannedFileCount, groupByFileSizeCount,
        candidateFileCount);
  }

}
