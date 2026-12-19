package local.dedupe.hash;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest; // for SHA-256
import java.security.NoSuchAlgorithmException;
import java.io.InputStream;
import java.util.HexFormat;

import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.StandardOpenOption;

public class Sha256FileHasher implements FileHasher {

  private static final int EDGE_BYTE = 64 * 1024;
  private static final int READ_BYTE_BUFFER = 64 * 1024;

  @Override
  public String hashEdge(Path file) throws IOException {
    long fileSizeBytes = Files.size(file);
    MessageDigest digest = createEngine();

    // if the file is at max 128KB or less, then we hash the whole file since check
    // the start and end are no different
    if (fileSizeBytes <= 2L * EDGE_BYTE) {
      hashFullFileContents(file, digest);
      return convertBackToHex(digest);
    }

    hashFileFromRange(file, 0L, EDGE_BYTE, digest); // read from the start
    hashFileFromRange(file, fileSizeBytes - EDGE_BYTE, EDGE_BYTE, digest); // read from the end
    return convertBackToHex(digest);
  }

  @Override
  public String hashFull(Path file) throws IOException {
    MessageDigest digest = createEngine();
    hashFullFileContents(file, digest);
    return convertBackToHex(digest);
  }

  // create the hashing engine
  private MessageDigest createEngine() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }

  // hash full file contents
  private void hashFullFileContents(Path file, MessageDigest digest) throws IOException {
    try (InputStream inputStream = Files.newInputStream(file)) { // read file sequentially
      byte[] byteBlock = new byte[READ_BYTE_BUFFER]; // 64KB
      int bytesRead;
      // keep adding until reaching the end (i.e. read() returns -1)
      while ((bytesRead = inputStream.read(byteBlock)) != -1) {
        digest.update(byteBlock, 0, bytesRead);
      }
    }
  }

  // hash start and end
  private void hashFileFromRange(Path file, long startByte, int byteCount, MessageDigest digest) throws IOException {
    try (SeekableByteChannel channel = Files.newByteChannel(file, StandardOpenOption.READ)) { // use SeekableByteChannel
                                                                                               // to avoid reading the
                                                                                               // file sequentially
      channel.position(startByte);
      ByteBuffer bufferBlock = ByteBuffer.allocate(byteCount); // 64KB
      // keep reading until reaching 64KB
      while (bufferBlock.hasRemaining()) {
        if (channel.read(bufferBlock) == -1) {
          break;
        }
      }
      digest.update(bufferBlock.array(), 0, bufferBlock.position());
    }

  }

  // convert back to hexadecimal format
  private String convertBackToHex(MessageDigest digest) {
    return HexFormat.of().formatHex(digest.digest());
  }
}
