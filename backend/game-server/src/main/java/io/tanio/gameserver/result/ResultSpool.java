package io.tanio.gameserver.result;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.game.result.LifeResult;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import lombok.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Every life result goes through files (realtime-and-rooms.md §9, D117). Once per second, on one thread, {@link #runOnce()}:
 * <ol>
 * <li>takes the new results from the queue and writes them into new files of at most 100 results: results-(time).jsonl, written as
 * .tmp, flushed to disk, then renamed;</li>
 * <li>sends the files, oldest first, one call per file. On 200 the results that ranking refused go to refused/(same name), then
 * the file is deleted. On an error it stops and tries again after 1, 2, 4 … 60 s.</li>
 * </ol>
 * There is only this one way, so the way for "ranking is down" runs every second. A line that can't be read is skipped with an ERROR.
 */
public final class ResultSpool {

    private static final Logger log = LoggerFactory.getLogger(ResultSpool.class);

    /** One call to ranking. On a busy server 500 lives once took ranking longer than the read timeout of 10 s; 100 about 2 s (D135). */
    public static final int MAX_PER_FILE = 100;
    static final String PREFIX = "results-";
    static final String SUFFIX = ".jsonl";
    static final String TMP = ".tmp";
    private static final DateTimeFormatter NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss.SSS'Z'").withZone(ZoneOffset.UTC);
    private static final long FIRST_BACKOFF_MS = 1000;
    private static final long MAX_BACKOFF_MS = 60_000;
    private static final Duration OLD = Duration.ofMinutes(5);
    private static final Duration OLD_LOG_EVERY = Duration.ofMinutes(1);

    private final Path dir;
    private final Path refusedDir;
    private final ResultSender sender;
    private final ObjectMapper json;
    private final Clock clock;
    private final Queue<LifeResult> queue = new ConcurrentLinkedQueue<>();
    /** Taken from the queue but not yet in a file, because the last write failed: written first next time. */
    private final List<LifeResult> unwritten = new ArrayList<>();

    private long backoffMs;
    private Instant nextTry = Instant.MIN;
    private Instant lastOldLog = Instant.MIN;
    private int fileNumber;
    private volatile Status status = new Status(0, 0, 0);

    public ResultSpool(Path dir, ResultSender sender, ObjectMapper json, Clock clock) {
        this.dir = dir;
        this.refusedDir = dir.resolve("refused");
        this.sender = sender;
        this.json = json;
        this.clock = clock;
    }

    /** Files waiting, the age of the oldest, refused files. */
    @Value
    public static class Status {
        int files;
        long oldestSec;
        int refused;
    }

    /**
     * Makes the folders and keeps the files that a stopped process left: a .tmp file becomes a normal one, its broken last line is
     * skipped when it's sent.
     */
    public void open() {
        try {
            Files.createDirectories(refusedDir);
            for (Path tmp : list(dir, "*" + SUFFIX + TMP)) {
                Path file = dir.resolve(tmp.getFileName().toString().replace(TMP, ""));
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE);
                log.warn("Spool: {} was left by a stopped process; it will be sent", file.getFileName());
            }
            updateStatus(list(dir, PREFIX + "*" + SUFFIX));
        } catch (IOException e) {
            throw new UncheckedIOException("The spool folder " + dir + " can't be used", e);
        }
        log.info("Spool {}: {} files waiting, {} refused", dir, status.getFiles(), status.getRefused());
    }

    /** From the room workers. */
    public void add(LifeResult result) {
        queue.add(result);
    }

    public Status status() {
        return status;
    }

    /** One run of the spool thread. Errors are logged; the next run tries again. */
    public void runOnce() {
        try {
            writeNew();
            Instant now = clock.instant();
            List<Path> files = list(dir, PREFIX + "*" + SUFFIX);
            if (!now.isBefore(nextTry)) {
                sendAll(files);
                files = list(dir, PREFIX + "*" + SUFFIX);
            }
            updateStatus(files);
            warnIfOld(now);
        } catch (IOException | RuntimeException e) {
            log.error("Spool: a run failed; it tries again in a second ({})", dir, e);
        }
    }

    /** At the stop: the queue into a file; it's sent after the next start if not before. */
    public void flush() {
        try {
            writeNew();
            updateStatus(list(dir, PREFIX + "*" + SUFFIX));
        } catch (IOException | RuntimeException e) {
            log.error("Spool: the last results can't be written into {}; they are lost", dir, e);
        }
    }

    // ---------------------------------------------------------------- 1 write

    /**
     * The spool thread and the stop may both write; the sending is only done by the spool thread. If a write fails (disk full), the
     * results stay in memory and are written first next time.
     */
    private synchronized void writeNew() throws IOException {
        LifeResult result;
        while ((result = queue.poll()) != null) {
            unwritten.add(result);
        }
        while (!unwritten.isEmpty()) {
            List<LifeResult> batch = unwritten.subList(0, Math.min(MAX_PER_FILE, unwritten.size()));
            write(batch);
            batch.clear();
        }
    }

    /** A .tmp file first, then the rename, so a sender never sees half a file; a failed write leaves no file. */
    private void write(List<LifeResult> results) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(results.size() * 400);
        for (LifeResult r : results) {
            bytes.write(json.writeValueAsBytes(r));
            bytes.write('\n');
        }
        String name = PREFIX + NAME_TIME.format(clock.instant()) + "-" + String.format("%03d", fileNumber++ % 1000) + SUFFIX;
        Path tmp = dir.resolve(name + TMP);
        try {
            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes.toByteArray());
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            Files.move(tmp, dir.resolve(name), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // a .tmp file that stays is sent after the next start; ranking-service drops the results it has already
            }
            throw e;
        }
    }

    // ---------------------------------------------------------------- 2 send

    /**
     * The files in their order. After each one the new results go to disk, so a long catch-up (ranking was down for hours) never
     * keeps the results of the lives that end meanwhile only in memory.
     */
    private void sendAll(List<Path> files) throws IOException {
        for (Path file : files) {
            if (!Files.exists(file)) {
                continue; // an admin moved it
            }
            if (!send(file)) {
                backoffMs = backoffMs == 0 ? FIRST_BACKOFF_MS : Math.min(MAX_BACKOFF_MS, backoffMs * 2);
                nextTry = clock.instant().plusMillis(backoffMs);
                return;
            }
            backoffMs = 0;
            writeNew();
        }
    }

    /** @return false if ranking didn't answer; the file stays */
    private boolean send(Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        List<String> lifeIds = new ArrayList<>();
        int lineNumber = 0;
        for (byte[] raw : lines(Files.readAllBytes(file))) {
            lineNumber++;
            String line;
            try {
                line = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
            } catch (CharacterCodingException e) {
                log.error("Spool: line {} of {} isn't UTF-8 (a write cut off by a crash?) and is skipped", lineNumber, file.getFileName());
                continue;
            }
            if (line.trim().isEmpty()) {
                continue;
            }
            try {
                JsonNode node = json.readTree(line);
                if (!node.isObject()) {
                    throw new IllegalArgumentException("not a JSON object");
                }
                lines.add(line);
                lifeIds.add(node.path("lifeId").asText(null));
            } catch (JsonProcessingException | IllegalArgumentException e) {
                log.error("Spool: line {} of {} can't be read and is skipped: {}", lineNumber, file.getFileName(), e.getMessage());
            }
        }
        if (!lines.isEmpty()) {
            ResultSender.Answer answer;
            try {
                answer = sender.send(("[" + String.join(",", lines) + "]").getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                if (backoffMs == 0) {
                    log.warn("Spool: ranking-service can't take results ({}); they wait in {}", e.getMessage(), dir);
                }
                return false;
            } catch (ResultSender.RejectedException e) {
                Path target = refusedDir.resolve(file.getFileName());
                Files.write(target, (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
                Files.delete(file);
                log.error("Spool: ranking-service refused the whole file {} ({}); it is kept in {}; after the fix move it back to {}",
                        file.getFileName(), e.getMessage(), target, dir);
                return true;
            }
            keepRefused(file, lines, lifeIds, answer);
        }
        Files.delete(file);
        return true;
    }

    /** The lines of a file as bytes, without the line ends: each is decoded alone, so one bad line costs only itself. */
    static List<byte[]> lines(byte[] bytes) {
        List<byte[]> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i <= bytes.length; i++) {
            if (i == bytes.length || bytes[i] == '\n') {
                int end = i > start && bytes[i - 1] == '\r' ? i - 1 : i;
                if (i < bytes.length || end > start) {
                    lines.add(Arrays.copyOfRange(bytes, start, end));
                }
                start = i + 1;
            }
        }
        return lines;
    }

    private void keepRefused(Path file, List<String> lines, List<String> lifeIds, ResultSender.Answer answer) throws IOException {
        List<ResultSender.Refused> refused = answer.getRefused() == null ? Collections.emptyList() : answer.getRefused();
        if (refused.isEmpty()) {
            return;
        }
        Set<String> ids = new HashSet<>();
        for (ResultSender.Refused r : refused) {
            ids.add(r.getLifeId());
            log.error("Spool: ranking-service refused the result {}: {}", r.getLifeId(), r.getReason());
        }
        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (ids.contains(lifeIds.get(i))) {
                kept.append(lines.get(i)).append('\n');
            }
        }
        Path target = refusedDir.resolve(file.getFileName());
        Files.write(target, kept.toString().getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        log.error("Spool: {} refused results are kept in {}; after the fix move the file back to {}", refused.size(), target, dir);
    }

    // ---------------------------------------------------------------- status

    private void updateStatus(List<Path> files) throws IOException {
        long oldest = 0;
        if (!files.isEmpty()) {
            oldest = Math.max(0, Duration.between(writtenAt(files.get(0)), clock.instant()).getSeconds());
        }
        status = new Status(files.size(), oldest, list(refusedDir, "*" + SUFFIX).size());
    }

    private void warnIfOld(Instant now) {
        if (status.getOldestSec() > OLD.getSeconds() && !now.isBefore(lastOldLog.plus(OLD_LOG_EVERY))) {
            lastOldLog = now;
            log.error("Spool: {} result files wait, the oldest for {} s; is ranking-service down?", status.getFiles(), status.getOldestSec());
        }
    }

    /** The time in the name, or the time of the last change for a file that an admin renamed. */
    private static Instant writtenAt(Path file) throws IOException {
        String name = file.getFileName().toString();
        int end = name.indexOf('Z');
        if (name.startsWith(PREFIX) && end > PREFIX.length()) {
            try {
                return NAME_TIME.parse(name.substring(PREFIX.length(), end + 1), Instant::from);
            } catch (DateTimeParseException e) {
                // fall through
            }
        }
        return Files.getLastModifiedTime(file).toInstant();
    }

    /** The files of the pattern, sorted by name: oldest first. */
    private static List<Path> list(Path folder, String glob) throws IOException {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder, glob)) {
            for (Path p : stream) {
                files.add(p);
            }
        }
        Collections.sort(files);
        return files;
    }
}
