import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Full-pack smoke test for Steve's MCP (milestone M9). Single file, JDK only; run with Java 21:
 *
 * <pre>java Smoke.java --url http://127.0.0.1:25599/mcp --token-file config/stevesmcp/token --out report.json
 *     [--world-setup setup.txt]</pre>
 *
 * Waits for the endpoint, checks the tool list, runs a fixed list of read-only calls that must work on a fresh
 * world without players, then the optional world-setup calls, writes a JSON report and exits 0 only without FAIL.
 *
 * <p>A world-setup line is {@code tool <name> <json-args> expect-ok|expect-error|expect-any [options] [checks]}.
 * Checks are {@code path op value}: path is dot keys with {@code [n]} (list index), {@code [key=value]} (first
 * list element with that value) and {@code length} (list size), or {@code $text} (the raw answer text); op is
 * {@code = != >= <= > < ~} (~ = contains); value is a number, true, false, null, a bare word or a JSON string in
 * double quotes. Options: {@code retry:N} (repeat a timed-out call up to N
 * times) and {@code warmup} (a failure of this call is reported but does not fail the run).
 */
public final class Smoke {

    static final String PROTOCOL = "2025-06-18";
    static final Duration CALL_TIMEOUT = Duration.ofSeconds(10);
    static final Duration STARTUP_WAIT = Duration.ofMinutes(10);
    static final Duration RETRY_PAUSE = Duration.ofSeconds(5);
    static final int MIN_TOOLS = 40;
    static final List<String> REQUIRED_TOOLS = List.of("server_info", "list_players", "read_container",
            "ae2_network_info", "rs_network_info", "colony_list", "ftb_list_teams", "ftb_claim_at",
            "ftb_quest_progress", "mek_read_block", "read_backpack");
    static final List<String> REQUIRED_INTEGRATIONS = List.of("ae2", "refinedstorage", "minecolonies", "ftbteams",
            "ftbchunks", "ftbquests", "mekanism", "sophisticatedbackpacks");
    /** Words in an answer that mean an integration broke against the real mod versions. */
    static final List<String> BAD_WORDS = List.of("Exception", "NoSuchMethodError", "NoClassDefFoundError");
    /** These answers echo server log lines and chat, which in a big pack often contain "Exception" anyway. */
    static final Set<String> NO_WORD_SCAN = Set.of("read_log", "read_events");

    static final java.util.regex.Pattern SETUP_LINE = java.util.regex.Pattern.compile("tool\\s+(\\S+)\\s+(\\{.*)");
    /** Marks a value missing from the answer (as opposed to a JSON null). */
    static final Object MISSING = new Object();

    enum Expect { OK, ERROR, ANY }

    record Call(String tool, String argsJson, Expect expect, String source, List<Check> checks, int retries,
                boolean warmup) {
    }

    static final class Result {
        String tool;
        Object args;
        String source;
        Expect expect;
        String status = "OK";
        String note = "";
        long ms;
        Boolean isError;
        String text = "";
        int attempts = 1;
        int checks;
        boolean timedOut;
    }

    static final class Fatal extends Exception {
        Fatal(String message) {
            super(message);
        }
    }

    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    final List<Result> results = new ArrayList<>();
    final List<String> problems = new ArrayList<>();
    String url;
    String token;
    String session;
    int nextId = 1;
    int pendingLines;

    public static void main(String[] argv) throws Exception {
        Map<String, String> opt = new LinkedHashMap<>();
        for (int i = 0; i < argv.length; i++) {
            if (argv[i].startsWith("--") && i + 1 < argv.length) {
                opt.put(argv[i], argv[++i]);
            } else {
                usage("unexpected argument: " + argv[i]);
            }
        }
        if (!opt.containsKey("--url") || !opt.containsKey("--token-file") || !opt.containsKey("--out")) {
            usage("--url, --token-file and --out are required");
        }
        Smoke smoke = new Smoke();
        smoke.url = opt.get("--url");
        smoke.token = Files.readString(Path.of(opt.get("--token-file")), StandardCharsets.UTF_8)
                .replace("\uFEFF", "").trim();
        System.exit(smoke.run(opt.get("--world-setup"), Path.of(opt.get("--out"))));
    }

    static void usage(String why) {
        System.err.println(why);
        System.err.println("usage: java Smoke.java --url http://127.0.0.1:25599/mcp --token-file <path>"
                + " --out <report.json> [--world-setup <file>]");
        System.exit(2);
    }

    int run(String setupFile, Path out) throws Exception {
        Instant started = Instant.now();
        List<String> tools = List.of();
        try {
            waitAndInitialize();
            tools = listTools();
            checkTools(tools);
            for (Call call : builtInCalls()) {
                runCall(call);
            }
            if (setupFile != null) {
                for (Call call : readSetup(Path.of(setupFile))) {
                    runCall(call);
                }
            }
        } catch (Fatal e) {
            problems.add("FATAL: " + e.getMessage());
        }
        boolean passed = problems.isEmpty() && results.stream().noneMatch(r -> r.status.equals("FAIL"));
        writeReport(out, started, tools, passed);
        printSummary(passed, out);
        return passed ? 0 : 1;
    }

    // ---------------------------------------------------------------- MCP over HTTP

    /** Polls every 5 s until initialize answers 200 (the full pack takes minutes to start), then initializes. */
    void waitAndInitialize() throws Fatal, InterruptedException {
        Instant deadline = Instant.now().plus(STARTUP_WAIT);
        String init = "{\"jsonrpc\":\"2.0\",\"id\":0,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\""
                + PROTOCOL + "\",\"capabilities\":{},\"clientInfo\":{\"name\":\"stevesmcp-smoke\",\"version\":\"1\"}}}";
        String last = "";
        while (true) {
            try {
                HttpResponse<String> answer = send(init, false);
                if (answer.statusCode() == 401 || answer.statusCode() == 403) {
                    throw new Fatal("the server refused the token (HTTP " + answer.statusCode() + ")");
                }
                if (answer.statusCode() == 200) {
                    Map<?, ?> message = rpcMessage(answer.body());
                    if (message.containsKey("error")) {
                        throw new Fatal("initialize failed: " + Json.write(message.get("error")));
                    }
                    session = answer.headers().firstValue("Mcp-Session-Id").orElse(null);
                    send("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", true);
                    System.out.println("connected to " + url);
                    return;
                }
                last = "HTTP " + answer.statusCode();
            } catch (IOException e) {
                last = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
            } catch (RuntimeException e) {
                throw new Fatal("initialize answer could not be read: " + e.getMessage());
            }
            if (Instant.now().isAfter(deadline)) {
                throw new Fatal("no MCP endpoint at " + url + " after " + STARTUP_WAIT.toMinutes()
                        + " minutes (last: " + last + ")");
            }
            System.out.println("waiting for " + url + " (" + last + ")");
            Thread.sleep(5000);
        }
    }

    HttpResponse<String> send(String body, boolean withSession) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .timeout(CALL_TIMEOUT)
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (withSession && session != null) {
            request.header("Mcp-Session-Id", session).header("MCP-Protocol-Version", PROTOCOL);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /**
     * The JSON-RPC answer from a body that is either plain JSON or SSE. For SSE the {@code data:} lines of each
     * event are joined; the last event that carries a result or an error is the answer.
     */
    static Map<?, ?> rpcMessage(String body) {
        String trimmed = body.strip();
        if (trimmed.startsWith("{")) {
            return (Map<?, ?>) Json.parse(trimmed);
        }
        Map<?, ?> found = null;
        StringBuilder data = new StringBuilder();
        for (String line : (body + "\n\n").split("\r?\n", -1)) {
            if (line.startsWith("data:")) {
                data.append(data.length() > 0 ? "\n" : "").append(line.substring(5).stripLeading());
            } else if (line.isEmpty() && data.length() > 0) {
                Object event = Json.parse(data.toString());
                data.setLength(0);
                if (event instanceof Map<?, ?> m && (m.containsKey("result") || m.containsKey("error"))) {
                    found = m;
                }
            }
        }
        if (found == null) {
            throw new IllegalArgumentException("no JSON-RPC answer in: " + cut(body, 200));
        }
        return found;
    }

    /** One request with an id; HTTP and JSON-RPC errors become exceptions carrying the reason. */
    Map<?, ?> request(String method, String paramsJson) throws IOException, InterruptedException {
        String body = "{\"jsonrpc\":\"2.0\",\"id\":" + (nextId++) + ",\"method\":\"" + method + "\""
                + (paramsJson == null ? "" : ",\"params\":" + paramsJson) + "}";
        HttpResponse<String> answer = send(body, true);
        if (answer.statusCode() != 200) {
            throw new IOException("HTTP " + answer.statusCode() + ": " + cut(answer.body(), 200));
        }
        return rpcMessage(answer.body());
    }

    List<String> listTools() throws Fatal, InterruptedException {
        List<String> names = new ArrayList<>();
        String cursor = null;
        try {
            do {
                Map<?, ?> message = request("tools/list",
                        cursor == null ? null : "{\"cursor\":" + Json.write(cursor) + "}");
                if (message.containsKey("error")) {
                    throw new Fatal("tools/list failed: " + Json.write(message.get("error")));
                }
                Map<?, ?> result = (Map<?, ?>) message.get("result");
                for (Object tool : (List<?>) result.get("tools")) {
                    names.add(String.valueOf(((Map<?, ?>) tool).get("name")));
                }
                cursor = result.get("nextCursor") instanceof String s ? s : null;
            } while (cursor != null);
        } catch (IOException | RuntimeException e) {
            throw new Fatal("tools/list failed: " + e);
        }
        return names;
    }

    void checkTools(List<String> tools) {
        System.out.println(tools.size() + " tools listed");
        if (tools.size() < MIN_TOOLS) {
            problems.add("only " + tools.size() + " tools listed, expected at least " + MIN_TOOLS);
        }
        for (String required : REQUIRED_TOOLS) {
            if (!tools.contains(required)) {
                problems.add("tool missing (its integration did not load?): " + required);
            }
        }
    }

    // ---------------------------------------------------------------- the calls

    /** Read-only calls that must work on a freshly generated world with no players online. */
    List<Call> builtInCalls() {
        String pos = "\"x\":0,\"y\":64,\"z\":0";
        String ow = "\"dimension\":\"minecraft:overworld\"";
        return List.of(
                call("server_info", "{}", Expect.OK),
                call("list_mods", "{\"search\":\"ae2\"}", Expect.OK),
                call("list_players", "{}", Expect.OK),
                call("get_world_state", "{" + ow + "}", Expect.OK),
                call("list_registry", "{\"registry\":\"minecraft:item\",\"search\":\"ae2:\"}", Expect.OK),
                call("get_recipes", "{\"item\":\"ae2:controller\"}", Expect.OK),
                call("get_recipes", "{\"item\":\"mekanism:basic_bin\"}", Expect.OK),
                call("query_blocks", "{" + ow + ",\"min_x\":0,\"min_y\":60,\"min_z\":0,"
                        + "\"max_x\":0,\"max_y\":70,\"max_z\":0,\"limit\":50}", Expect.OK),
                call("get_block", "{" + pos + "," + ow + "}", Expect.OK),
                call("list_entities", "{" + pos + "," + ow + ",\"radius\":32}", Expect.OK),
                call("read_log", "{\"lines\":20}", Expect.OK),
                call("read_events", "{}", Expect.OK),
                call("find_containers", "{" + pos + "," + ow + ",\"radius\":16}", Expect.OK),
                call("colony_list", "{}", Expect.OK),
                call("ftb_list_teams", "{}", Expect.OK),
                call("ftb_claim_at", "{" + pos + "," + ow + "}", Expect.OK),
                // No team exists on an empty world: an error result is normal here, only breakage fails.
                call("ftb_quest_progress", "{\"team\":\"smoke-test-no-such-team\"}", Expect.ANY),
                // The pack's quest book may or may not have a quest titled like this; either answer is fine.
                call("ftb_quest", "{\"quest\":\"welcome\"}", Expect.ANY),
                // No AE2 network at spawn: an error result ("no network") is the expected answer.
                call("ae2_network_info", "{" + pos + "," + ow + "}", Expect.ERROR));
    }

    static Call call(String tool, String args, Expect expect) {
        return new Call(tool, args, expect, "built-in", List.of(), 0, false);
    }

    /**
     * Lines {@code tool <name> <json-args> expect-ok|expect-error|expect-any [retry:N] [warmup] [checks]}; blank
     * lines and {@code #} comments skipped. {@code #R3 } lines are checks for tools not written yet: counted only.
     */
    List<Call> readSetup(Path file) throws Fatal {
        List<Call> calls = new ArrayList<>();
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new Fatal("cannot read world-setup file " + file + ": " + e.getMessage());
        }
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.startsWith("#R3 ")) {
                pendingLines++;
            }
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String where = file.getFileName() + ":" + (i + 1);
            try {
                calls.add(parseSetupLine(line, where));
            } catch (RuntimeException e) {
                problems.add(where + ": " + e.getMessage() + ": " + line);
            }
        }
        return calls;
    }

    static Call parseSetupLine(String line, String where) {
        java.util.regex.Matcher m = SETUP_LINE.matcher(line);
        if (!m.matches()) {
            throw new IllegalArgumentException("not 'tool <name> <json-args> expect-ok|expect-error|expect-any ...'");
        }
        String rest = m.group(2);
        int end;
        try {
            end = Json.prefixEnd(rest);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("arguments are not valid JSON: " + e.getMessage());
        }
        String json = rest.substring(0, end);
        List<String> words = words(rest.substring(end));
        if (words.isEmpty()) {
            throw new IllegalArgumentException("expect-ok, expect-error or expect-any missing after the arguments");
        }
        Expect expect = switch (words.get(0)) {
            case "expect-ok" -> Expect.OK;
            case "expect-error" -> Expect.ERROR;
            case "expect-any" -> Expect.ANY;
            default -> throw new IllegalArgumentException("expected expect-ok|expect-error|expect-any, found "
                    + words.get(0));
        };
        List<Check> checks = new ArrayList<>();
        int retries = 0;
        boolean warmup = false;
        for (String word : words.subList(1, words.size())) {
            if (word.equals("warmup")) {
                warmup = true;
            } else if (word.matches("retry:\\d{1,2}")) {
                retries = Integer.parseInt(word.substring(6));
            } else {
                checks.add(Check.parse(word));
            }
        }
        return new Call(m.group(1), json, expect, where, List.copyOf(checks), retries, warmup);
    }

    /** Splits on whitespace outside double quotes (JSON string escapes respected). */
    static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean quoted = false;
        for (int k = 0; k < text.length(); k++) {
            char c = text.charAt(k);
            if (quoted && c == '\\' && k + 1 < text.length()) {
                word.append(c).append(text.charAt(++k));
                continue;
            }
            if (c == '"') {
                quoted = !quoted;
            }
            if (!quoted && Character.isWhitespace(c)) {
                if (word.length() > 0) {
                    out.add(word.toString());
                    word.setLength(0);
                }
            } else {
                word.append(c);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("unclosed quote");
        }
        if (word.length() > 0) {
            out.add(word.toString());
        }
        return out;
    }

    // ---------------------------------------------------------------- running one call

    /** Runs a call, repeating it after a timeout when the line allows retries, and records the last attempt. */
    void runCall(Call call) throws InterruptedException {
        Result r = attempt(call);
        int tries = 1;
        while (r.status.equals("FAIL") && r.timedOut && tries <= call.retries()) {
            System.out.printf("%-14s %-20s %6d ms  %s (retrying)%n", "TIMEOUT", call.tool(), r.ms, r.note);
            Thread.sleep(RETRY_PAUSE.toMillis());
            r = attempt(call);
            tries++;
        }
        r.attempts = tries;
        if (tries > 1) {
            r.note = join(r.note, "attempt " + tries + " of " + (call.retries() + 1));
        }
        if (call.warmup() && r.status.equals("FAIL")) {
            r.status = "WARMUP-FAIL";
            r.note = join(r.note, "warm-up call, not counted");
        }
        results.add(r);
        System.out.printf("%-14s %-20s %6d ms  %s%n", r.status, call.tool(), r.ms, r.note);
    }

    Result attempt(Call call) throws InterruptedException {
        Result r = new Result();
        r.tool = call.tool();
        r.source = call.source();
        r.expect = call.expect();
        Object args = Json.parse(call.argsJson());
        r.args = args;
        String params = "{\"name\":" + Json.write(call.tool()) + ",\"arguments\":" + Json.write(args) + "}";
        long start = System.nanoTime();
        Map<?, ?> message;
        try {
            message = request("tools/call", params);
        } catch (HttpTimeoutException e) {
            r.timedOut = true;
            return finish(r, start, "FAIL", "no answer within " + CALL_TIMEOUT.toSeconds() + " s");
        } catch (IOException | RuntimeException e) {
            return finish(r, start, "FAIL", "transport: " + e);
        }
        r.ms = (System.nanoTime() - start) / 1_000_000;
        if (message.containsKey("error")) {
            return finish(r, start, "FAIL", "JSON-RPC error: " + cut(Json.write(message.get("error")), 300));
        }
        Map<?, ?> result = message.get("result") instanceof Map<?, ?> m ? m : Map.of();
        r.isError = Boolean.TRUE.equals(result.get("isError"));
        String text = resultText(result);
        r.text = cut(text, 300);
        r.timedOut = r.ms > CALL_TIMEOUT.toMillis() || r.isError && text.startsWith("the game did not answer");
        String status = "OK";
        String note = "";
        if (r.ms > CALL_TIMEOUT.toMillis()) {
            status = "FAIL";
            note = "took " + r.ms + " ms";
        } else if (call.expect() == Expect.OK && r.isError) {
            status = "FAIL";
            note = r.timedOut ? "game thread timeout" : "error result where success was required";
        } else if (call.expect() == Expect.ERROR && !r.isError) {
            if (call.source().equals("built-in") && text.replace(" ", "").contains("\"loaded\":false")) {
                // Spawn chunks are not always at 0,0; an unloaded chunk is a valid answer, not breakage.
                note = "chunk not loaded, so no network check";
            } else {
                status = "FAIL";
                note = "success where an error result was expected";
            }
        } else if (r.isError && (text.startsWith("tool failed:") || text.startsWith("the game did not answer"))) {
            // The dispatcher's catch-all (the tool threw something unexpected) or its own game-thread timeout.
            status = "FAIL";
            note = text.startsWith("tool failed:") ? "unexpected exception inside the tool" : "game thread timeout";
        } else if (call.expect() == Expect.ERROR || r.isError) {
            status = "EXPECTED-ERROR";
        }
        String bad = BAD_WORDS.stream().filter(text::contains).findFirst().orElse(null);
        if (bad != null) {
            if (NO_WORD_SCAN.contains(call.tool())) {
                note = join(note, "log text mentions " + bad + " (not checked)");
            } else {
                status = "FAIL";
                note = join(note, "answer contains " + bad);
            }
        }
        if (!r.isError && !status.equals("FAIL")) {
            String why = checkContent(call, text);
            if (why != null) {
                status = "FAIL";
                note = join(note, why);
            }
        }
        if (!status.equals("FAIL") && !call.checks().isEmpty()) {
            r.checks = call.checks().size();
            String why = runChecks(call.checks(), text);
            if (why != null) {
                status = "FAIL";
                note = join(note, why);
                r.text = cut(text, 2000);
            }
        }
        r.status = status;
        r.note = note;
        return r;
    }

    static Result finish(Result r, long start, String status, String note) {
        r.ms = (System.nanoTime() - start) / 1_000_000;
        r.status = status;
        r.note = note;
        return r;
    }

    /** Runs every value check on the answer; returns all failures joined, or null when all passed. */
    static String runChecks(List<Check> checks, String text) {
        Object answer = MISSING;
        String notJson = null;
        List<String> failed = new ArrayList<>();
        for (Check check : checks) {
            if (!check.raw() && answer == MISSING && notJson == null) {
                try {
                    answer = Json.parse(text);
                } catch (RuntimeException e) {
                    notJson = e.getMessage();
                }
            }
            String why;
            if (check.raw()) {
                why = check.test(text);
            } else if (notJson != null) {
                why = "check " + check.text() + ": answer is not JSON (" + notJson + ")";
            } else {
                why = check.test(answer);
            }
            if (why != null) {
                failed.add(why);
            }
        }
        return failed.isEmpty() ? null : String.join("; ", failed);
    }

    /** All text content blocks of a tools/call result, joined. */
    static String resultText(Map<?, ?> result) {
        StringBuilder text = new StringBuilder();
        if (result.get("content") instanceof List<?> blocks) {
            for (Object block : blocks) {
                if (block instanceof Map<?, ?> b && b.get("text") instanceof String s) {
                    text.append(text.length() > 0 ? "\n" : "").append(s);
                }
            }
        }
        return text.toString();
    }

    /** Extra checks on the answers of a few built-in calls. Returns why it failed, or null. */
    static String checkContent(Call call, String text) {
        if (!call.source().equals("built-in")) {
            return null;
        }
        Object parsed;
        try {
            parsed = Json.parse(text);
        } catch (RuntimeException e) {
            return "answer is not JSON: " + e.getMessage();
        }
        Map<?, ?> answer = parsed instanceof Map<?, ?> m ? m : Map.of();
        if (call.tool().equals("server_info")) {
            if (!"1.21.1".equals(answer.get("minecraft_version"))) {
                return "minecraft_version is " + answer.get("minecraft_version") + ", expected 1.21.1";
            }
            List<?> have = answer.get("integrations") instanceof List<?> l ? l : List.of();
            List<String> missing = REQUIRED_INTEGRATIONS.stream().filter(id -> !have.contains(id)).toList();
            return missing.isEmpty() ? null : "integrations missing: " + missing;
        }
        if (call.tool().equals("list_registry")) {
            Object total = answer.get("total");
            return total instanceof Number n && n.longValue() > 0 ? null : "no ae2: items (total " + total + ")";
        }
        return null;
    }

    static String join(String a, String b) {
        return a.isEmpty() ? b : a + "; " + b;
    }

    static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ---------------------------------------------------------------- value checks

    /**
     * One {@code path op value} check. Path segments: {@code key}, {@code [n]} (list index), {@code [key=value]}
     * (first list element whose key has that value), {@code length} on a list (its size). {@code $text} is the raw
     * answer text. A path that is not in the answer always fails.
     */
    record Check(String text, List<String> path, String op, Object expected) {

        static final List<String> OPS = List.of("!=", ">=", "<=", "=", ">", "<", "~");

        boolean raw() {
            return path.size() == 1 && path.get(0).equals("$text");
        }

        static Check parse(String word) {
            int depth = 0;
            int at = -1;
            for (int k = 0; k < word.length() && at < 0; k++) {
                char c = word.charAt(k);
                if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth--;
                } else if (depth == 0 && "=!<>~".indexOf(c) >= 0) {
                    at = k;
                }
            }
            if (at <= 0) {
                throw new IllegalArgumentException("not 'path op value' (op is = != >= <= > < ~): " + word);
            }
            final int opAt = at;
            String op = OPS.stream().filter(o -> word.startsWith(o, opAt)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("unknown operator in " + word));
            String value = word.substring(at + op.length());
            if (value.isEmpty()) {
                throw new IllegalArgumentException("no value after the operator (use \"\" for an empty text): " + word);
            }
            Object expected = value(value);
            if (Set.of(">=", "<=", ">", "<").contains(op) && !(expected instanceof Number)) {
                throw new IllegalArgumentException(op + " needs a number: " + word);
            }
            return new Check(word, segments(word.substring(0, at)), op, expected);
        }

        static Object value(String v) {
            if (v.startsWith("\"")) {
                return Json.parse(v);
            }
            if (v.equals("null")) {
                return null;
            }
            if (v.equals("true") || v.equals("false")) {
                return Boolean.valueOf(v);
            }
            if (v.matches("-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?")) {
                return Json.parse(v);
            }
            return v;
        }

        static List<String> segments(String path) {
            if (path.equals("$text")) {
                return List.of(path);
            }
            List<String> out = new ArrayList<>();
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\\.?([A-Za-z0-9_$:-]+)|(\\[[^\\]]+\\])").matcher(path);
            int pos = 0;
            while (pos < path.length() && m.find(pos) && m.start() == pos && !(pos == 0 && path.startsWith("."))) {
                out.add(m.group(1) != null ? m.group(1) : m.group(2));
                pos = m.end();
            }
            if (pos != path.length() || out.isEmpty()) {
                throw new IllegalArgumentException("bad path '" + path + "' (use a.b[0].c or list[key=value].c)");
            }
            return out;
        }

        /** The value at the path, or {@link #MISSING}. */
        Object resolve(Object node) {
            for (String seg : path) {
                if (seg.startsWith("[") && node instanceof List<?> list) {
                    String inner = seg.substring(1, seg.length() - 1);
                    int eq = inner.indexOf('=');
                    if (eq < 0) {
                        int index = inner.matches("\\d{1,6}") ? Integer.parseInt(inner) : -1;
                        node = index >= 0 && index < list.size() ? list.get(index) : MISSING;
                    } else {
                        String key = inner.substring(0, eq);
                        Object want = value(inner.substring(eq + 1));
                        Object found = MISSING;
                        for (Object e : list) {
                            if (e instanceof Map<?, ?> map && map.containsKey(key) && same(map.get(key), want)) {
                                found = e;
                                break;
                            }
                        }
                        node = found;
                    }
                } else if (seg.equals("length") && node instanceof List<?> list) {
                    node = (long) list.size();
                } else if (!seg.startsWith("[") && node instanceof Map<?, ?> map && map.containsKey(seg)) {
                    node = map.get(seg);
                } else {
                    node = MISSING;
                }
                if (node == MISSING) {
                    return MISSING;
                }
            }
            return node;
        }

        /** Why the check failed on this answer (a parsed JSON value, or the raw text for $text), or null. */
        String test(Object answer) {
            Object actual = raw() ? answer : resolve(answer);
            if (actual == MISSING) {
                return text + " failed: not in the answer";
            }
            boolean ok = switch (op) {
                case "=" -> same(actual, expected);
                case "!=" -> !same(actual, expected);
                case "~" -> contains(actual, expected);
                default -> actual instanceof Number a && compare(a, (Number) expected, op);
            };
            return ok ? null : text + " failed: actual " + cut(Json.write(actual), 200);
        }

        static boolean same(Object actual, Object expected) {
            if (actual instanceof Number a && expected instanceof Number e) {
                return order(a, e) == 0;
            }
            return java.util.Objects.equals(actual, expected);
        }

        /** Exact for longs and finite doubles (2000000 equals 2.0E6); NaN and infinities fall back to double. */
        static int order(Number a, Number e) {
            try {
                return new java.math.BigDecimal(a.toString()).compareTo(new java.math.BigDecimal(e.toString()));
            } catch (NumberFormatException nonFinite) {
                return Double.compare(a.doubleValue(), e.doubleValue());
            }
        }

        static boolean compare(Number a, Number e, String op) {
            int c = order(a, e);
            return switch (op) {
                case ">=" -> c >= 0;
                case "<=" -> c <= 0;
                case ">" -> c > 0;
                default -> c < 0;
            };
        }

        /** Text contains the value; a list has an element equal to (or a text containing) it; else JSON text. */
        static boolean contains(Object actual, Object expected) {
            String want = expected instanceof String w ? w : Json.write(expected);
            if (actual instanceof List<?> list) {
                return list.stream().anyMatch(e -> same(e, expected) || e instanceof String el && el.contains(want));
            }
            return (actual instanceof String a ? a : Json.write(actual)).contains(want);
        }
    }

    // ---------------------------------------------------------------- report

    void writeReport(Path out, Instant started, List<String> tools, boolean passed) throws IOException {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("passed", passed);
        report.put("url", url);
        report.put("started", started.toString());
        report.put("finished", Instant.now().toString());
        report.put("tool_count", tools.size());
        report.put("tools", tools);
        report.put("problems", problems);
        report.put("pending_lines", pendingLines);
        List<Object> calls = new ArrayList<>();
        for (Result r : results) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("tool", r.tool);
            c.put("args", r.args);
            c.put("source", r.source);
            c.put("expect", r.expect.name().toLowerCase());
            c.put("status", r.status);
            c.put("note", r.note);
            c.put("duration_ms", r.ms);
            c.put("is_error", r.isError);
            c.put("checks", r.checks);
            c.put("attempts", r.attempts);
            c.put("text", r.text);
            calls.add(c);
        }
        report.put("calls", calls);
        Path parent = out.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(out, Json.write(report) + "\n", StandardCharsets.UTF_8);
    }

    void printSummary(boolean passed, Path out) {
        System.out.println();
        System.out.printf("%-14s %-20s %8s  %s%n", "STATUS", "TOOL", "MS", "NOTE");
        for (Result r : results) {
            System.out.printf("%-14s %-20s %8d  %s%n", r.status, r.tool, r.ms, cut(r.note, 160));
        }
        long fails = results.stream().filter(r -> r.status.equals("FAIL")).count();
        long expected = results.stream().filter(r -> r.status.equals("EXPECTED-ERROR")).count();
        long warmups = results.stream().filter(r -> r.status.equals("WARMUP-FAIL")).count();
        int checks = results.stream().mapToInt(r -> r.checks).sum();
        System.out.println();
        for (String p : problems) {
            System.out.println("PROBLEM: " + p);
        }
        System.out.printf("%d calls, %d failed, %d expected errors, %d value checks, %d other problems%n",
                results.size(), fails, expected, checks, problems.size());
        if (warmups > 0) {
            System.out.println(warmups + " warm-up call(s) failed (not counted)");
        }
        if (pendingLines > 0) {
            System.out.println(pendingLines + " #R3 line(s) skipped: tools not written yet");
        }
        System.out.println("report: " + out.toAbsolutePath());
        System.out.println(passed ? "SMOKE TEST PASSED" : "SMOKE TEST FAILED");
    }

    // ---------------------------------------------------------------- JSON

    /** Minimal JSON: objects become LinkedHashMap, arrays ArrayList, numbers Long or Double. */
    static final class Json {
        private final String s;
        private int i;

        private Json(String s) {
            this.s = s;
        }

        static Object parse(String text) {
            Json p = new Json(text);
            Object value = p.value();
            p.space();
            if (p.i != p.s.length()) {
                throw p.error("trailing text");
            }
            return value;
        }

        /** End index of the JSON object at the start of text (setup lines carry checks after it). */
        static int prefixEnd(String text) {
            Json p = new Json(text);
            if (!(p.value() instanceof Map<?, ?>)) {
                throw new IllegalArgumentException("the arguments must be a JSON object");
            }
            return p.i;
        }

        private IllegalArgumentException error(String what) {
            return new IllegalArgumentException("bad JSON at " + i + ": " + what);
        }

        private void space() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
                i++;
            }
        }

        private Object value() {
            space();
            if (i >= s.length()) {
                throw error("unexpected end");
            }
            char c = s.charAt(i);
            if (c == '{') {
                Map<String, Object> map = new LinkedHashMap<>();
                i++;
                space();
                if (s.charAt(i) == '}') {
                    i++;
                    return map;
                }
                while (true) {
                    space();
                    if (s.charAt(i) != '"') {
                        throw error("expected a key");
                    }
                    String key = string();
                    space();
                    if (s.charAt(i++) != ':') {
                        throw error("expected ':'");
                    }
                    map.put(key, value());
                    space();
                    char next = s.charAt(i++);
                    if (next == '}') {
                        return map;
                    }
                    if (next != ',') {
                        throw error("expected ',' or '}'");
                    }
                }
            }
            if (c == '[') {
                List<Object> list = new ArrayList<>();
                i++;
                space();
                if (s.charAt(i) == ']') {
                    i++;
                    return list;
                }
                while (true) {
                    list.add(value());
                    space();
                    char next = s.charAt(i++);
                    if (next == ']') {
                        return list;
                    }
                    if (next != ',') {
                        throw error("expected ',' or ']'");
                    }
                }
            }
            if (c == '"') {
                return string();
            }
            if (s.startsWith("true", i)) {
                i += 4;
                return Boolean.TRUE;
            }
            if (s.startsWith("false", i)) {
                i += 5;
                return Boolean.FALSE;
            }
            if (s.startsWith("null", i)) {
                i += 4;
                return null;
            }
            int start = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) {
                i++;
            }
            String num = s.substring(start, i);
            if (num.isEmpty()) {
                throw error("unexpected '" + c + "'");
            }
            try {
                return num.matches("-?\\d+") ? (Object) Long.parseLong(num) : (Object) Double.parseDouble(num);
            } catch (NumberFormatException e) {
                return Double.parseDouble(num);
            }
        }

        private String string() {
            i++; // opening quote
            StringBuilder out = new StringBuilder();
            while (true) {
                if (i >= s.length()) {
                    throw error("unterminated string");
                }
                char c = s.charAt(i++);
                if (c == '"') {
                    return out.toString();
                }
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                char e = s.charAt(i++);
                switch (e) {
                    case 'n' -> out.append('\n');
                    case 't' -> out.append('\t');
                    case 'r' -> out.append('\r');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'u' -> {
                        out.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                    }
                    default -> out.append(e); // \" \\ \/
                }
            }
        }

        static String write(Object value) {
            StringBuilder out = new StringBuilder();
            write(value, out);
            return out.toString();
        }

        private static void write(Object value, StringBuilder out) {
            if (value == null) {
                out.append("null");
            } else if (value instanceof String str) {
                quote(str, out);
            } else if (value instanceof Number || value instanceof Boolean) {
                out.append(value);
            } else if (value instanceof Map<?, ?> map) {
                out.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    out.append(first ? "" : ",");
                    first = false;
                    quote(String.valueOf(entry.getKey()), out);
                    out.append(':');
                    write(entry.getValue(), out);
                }
                out.append('}');
            } else if (value instanceof List<?> list) {
                out.append('[');
                for (int k = 0; k < list.size(); k++) {
                    out.append(k == 0 ? "" : ",");
                    write(list.get(k), out);
                }
                out.append(']');
            } else {
                quote(String.valueOf(value), out);
            }
        }

        private static void quote(String str, StringBuilder out) {
            out.append('"');
            for (int k = 0; k < str.length(); k++) {
                char c = str.charAt(k);
                switch (c) {
                    case '"' -> out.append("\\\"");
                    case '\\' -> out.append("\\\\");
                    case '\n' -> out.append("\\n");
                    case '\r' -> out.append("\\r");
                    case '\t' -> out.append("\\t");
                    default -> {
                        if (c < 0x20) {
                            out.append(String.format("\\u%04x", (int) c));
                        } else {
                            out.append(c);
                        }
                    }
                }
            }
            out.append('"');
        }
    }
}
