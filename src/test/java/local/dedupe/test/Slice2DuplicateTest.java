package local.dedupe.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import local.dedupe.cli.CliArguments;
import local.dedupe.cli.RunMode;
import local.dedupe.hash.Sha256FileHasher;
import local.dedupe.model.DuplicateScanResult;
import local.dedupe.model.ExactCopyGroup;
import local.dedupe.model.FileEntry;
import local.dedupe.model.FileIndex;
import local.dedupe.scan.DuplicateDetector;

public final class Slice2DuplicateTest {

  private static final int EDGE_SIZE = 64 * 1024;

  public static void main(String[] args) throws Exception {
    Path root = Files.createTempDirectory("dedupe-slice2-");
    try {
      check("SHA-256 hashes empty file, full file and file edges", testHasher(root));
      check("detector separates exact copies from review candidates", testDetector(root));
    } finally {
      deleteFolder(root);
    }
  }

  private static boolean testHasher(Path root) throws Exception {
    Sha256FileHasher hasher = new Sha256FileHasher();
    Path empty = root.resolve("empty.bin");
    Files.write(empty, new byte[0]);
    if (!hasher.hashFull(empty)
        .equals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")) {
      return false;
    }

    byte[] start = filledBlock((byte) 1);
    byte[] middleA = filledBlock((byte) 2);
    byte[] middleB = filledBlock((byte) 3);
    byte[] end = filledBlock((byte) 4);

    Path first = root.resolve("first.bin");
    Path copy = root.resolve("copy.bin");
    Path sameEdges = root.resolve("same-edges.bin");
    Files.write(first, join(start, middleA, end));
    Files.write(copy, join(start, middleA, end));
    Files.write(sameEdges, join(start, middleB, end));

    return hasher.hashFull(first).equals(hasher.hashFull(copy))
        && hasher.hashEdge(first).equals(hasher.hashEdge(sameEdges))
        && !hasher.hashFull(first).equals(hasher.hashFull(sameEdges));
  }

  private static boolean testDetector(Path root) throws Exception {
    byte[] start = filledBlock((byte) 1);
    byte[] middleA = filledBlock((byte) 2);
    byte[] middleB = filledBlock((byte) 3);
    byte[] end = filledBlock((byte) 4);

    Path a = root.resolve("a.bin");
    Path b = root.resolve("b.bin");
    Path c = root.resolve("c.bin");
    Path small = root.resolve("small.txt");
    Files.write(a, join(start, middleA, end));
    Files.write(b, join(start, middleA, end));
    Files.write(c, join(start, middleB, end));
    Files.writeString(small, "tiny", java.nio.charset.StandardCharsets.UTF_8);

    CliArguments choices = new CliArguments(root, 0, RunMode.DRY_RUN);
    FileIndex index = new FileIndex(List.of(
        entry(root, a), entry(root, b), entry(root, c), entry(root, small)), 4, 0);

    DuplicateScanResult result = new DuplicateDetector(new Sha256FileHasher())
        .findDuplicates(choices, index);

    if (result.exactCopies().size() != 1 || result.candidateGroups().size() != 1) {
      return false;
    }
    ExactCopyGroup exactGroup = result.exactCopies().get(0);
    Set<Path> exactPaths = Set.copyOf(exactGroup.filePaths());
    Set<Path> reviewPaths = Set.copyOf(result.candidateGroups().get(0).filePaths());

    return exactPaths.equals(Set.of(a, b))
        && exactGroup.fileSizeBytes() == 3L * EDGE_SIZE
        && reviewPaths.equals(Set.of(a, b, c));
  }

  private static FileEntry entry(Path root, Path file) throws IOException {
    return new FileEntry(
        root.relativize(file),
        Files.size(file),
        Files.getLastModifiedTime(file).toMillis());
  }

  private static byte[] filledBlock(byte value) {
    byte[] block = new byte[EDGE_SIZE];
    Arrays.fill(block, value);
    return block;
  }

  private static byte[] join(byte[]... blocks) {
    int totalSize = Arrays.stream(blocks).mapToInt(block -> block.length).sum();
    byte[] combined = new byte[totalSize];
    int offset = 0;
    for (byte[] block : blocks) {
      System.arraycopy(block, 0, combined, offset, block.length);
      offset += block.length;
    }
    return combined;
  }

  private static void check(String label, boolean passed) {
    if (!passed) {
      throw new AssertionError("failed: " + label);
    }
    System.out.println("ok: " + label);
  }

  private static void deleteFolder(Path root) throws Exception {
    try (var paths = Files.walk(root)) {
      paths.sorted(Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        } catch (Exception ignored) {
          // best-effort cleanup of the temporary folder
        }
      });
    }
  }
}
