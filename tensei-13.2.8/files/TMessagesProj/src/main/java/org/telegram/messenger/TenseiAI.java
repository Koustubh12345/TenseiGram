package org.telegram.messenger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class TenseiAI {

    public interface Callback {
        void onResult(String text);
        void onError();
    }

    public interface ModelCheckCallback {
        // Results keyed by registry model id, in registry order:
        // true = the model answered a live test request, false = it did not.
        void onResult(java.util.LinkedHashMap<String, Boolean> results);
    }

    private static final String KILO_URL = TenseiSecurity.getKiloUrl();
    private static final String[] FREE_MODELS = new String[]{
            TenseiSecurity.getAiModel(0),
            TenseiSecurity.getAiModel(1),
            TenseiSecurity.getAiModel(2)
    };
    private static final String POLL_POST_URL = "https://text.pollinations.ai/openai";
    // Pollinations' current API. The Classic endpoint above no longer hosts ANY
    // vision model (its anonymous model list is a single text-only model).
    // Vision no longer routes here either: anonymous access to this API is a
    // one-request teaser, after which it requires an API key - see the
    // keyless gateway below, which is what photo requests actually use.
    private static final String GEN_POST_URL = "https://gen.pollinations.ai/v1/chat/completions";
    // Keyless free gateway (GrexLabs). Its ":free" vision models need no
    // account and no API key, and it speaks the same OpenAI chat-completions
    // format as the endpoints above. Verified live on 2026-12-04: both models
    // below read a test image correctly (shapes, colours and embedded text)
    // over this endpoint with no credentials at all.
    private static final String GREX_POST_URL = "https://api.grexlabs.in/v1/chat/completions";
    private static final String[] GREX_VISION_MODELS = new String[]{
            "meta/llama-4-maverick:free",
            "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free"
    };
    private static final String POLL_GET_BASE = "https://text.pollinations.ai/";
    private static final String[] POLL_GET_MODELS = new String[]{
            "openai"
    };
    private static final String[] DUCK_HOSTS = new String[]{
            "https://duck.ai",
            "https://duckduckgo.com"
    };
    private static final String[] DUCK_MODELS = new String[]{
            "gpt-4o-mini",
            "claude-3-haiku-20240307"
    };

    // ---- User-selectable models for /aimode (set with /aimodel <id>) ----
    // Ids verified against Pollinations' live model list (text.pollinations.ai/models)
    // and the Pollinations docs, Dec 2026. Requests go to the same Pollinations
    // OpenAI-compatible endpoint the failover chain already uses; if the chosen model
    // is unavailable the chain falls back automatically, so a stale id never breaks
    // /aimode - it just behaves like "auto".
    public static final String MODEL_AUTO = "auto";
    public static final String[][] MODELS = new String[][]{
            {"auto", "Auto (best available, automatic failover)"},
            {"openai", "GPT-5 Mini"},
            {"openai-fast", "GPT-5 Nano"},
            {"openai-large", "GPT-5.2"},
            {"mistral", "Mistral Small 3.2"},
            {"deepseek", "DeepSeek V3.2"},
            {"claude-fast", "Claude Haiku 4.5"},
            {"llama", "Llama Maverick"},
            {"gemini-fast", "Gemini 2.5 Flash Lite"},
            {"qwen-vision", "Qwen Vision"},
            {"qwen-coder", "Qwen3 Coder"},
    };

    public static boolean isKnownModel(String id) {
        if (id == null) {
            return false;
        }
        for (String[] m : MODELS) {
            if (m[0].equalsIgnoreCase(id)) {
                return true;
            }
        }
        return false;
    }

    public static String canonicalModelId(String id) {
        if (id != null) {
            for (String[] m : MODELS) {
                if (m[0].equalsIgnoreCase(id)) {
                    return m[0];
                }
            }
        }
        return MODEL_AUTO;
    }

    public static String modelLabel(String id) {
        if (id != null) {
            for (String[] m : MODELS) {
                if (m[0].equalsIgnoreCase(id)) {
                    return m[1];
                }
            }
        }
        return id;
    }

    // The registry entry whose photo asks are served by the vision route.
    // Careful: no Pollinations endpoint can serve images keylessly (Classic
    // hosts no vision model at all; the current API walls them behind a
    // key), so photo requests are served by the keyless gateway's vision
    // models (GREX_VISION_MODELS) whatever registry id is selected.
    public static boolean isVisionModel(String id) {
        return "openai".equals(id);
    }

    private static boolean looksBroken(String s) {
        if (s == null) {
            return true;
        }
        String t = s.trim();
        if (t.isEmpty()) {
            return true;
        }
        String low = t.toLowerCase(java.util.Locale.ENGLISH);
        if (t.length() < 400 && (low.contains("rate limit") || low.contains("rate-limit") || low.contains("too many requests") || low.contains("try again later") || low.contains("temporarily unavailable") || low.contains("service unavailable") || low.contains("overloaded"))) {
            return true;
        }
        if (t.startsWith("{") && t.endsWith("}") && low.contains("\"error\"")) {
            return true;
        }
        return false;
    }

    public static void ask(String prompt, Callback callback) {
        ask(prompt, MODEL_AUTO, callback);
    }

    // Ask with a preferred model (a Pollinations model id, or MODEL_AUTO).
    // The preferred model is tried first; on any failure the full legacy
    // failover chain runs, so /aimode never gets worse than before.
    public static void ask(String prompt, String preferredModel, Callback callback) {
        runChain(prompt, null, preferredModel, false, null, callback);
    }

    // Live status check of every registry model: one tiny test request per
    // model, through the same route that model would actually serve on -
    // text models via the text chain's endpoint, the vision entry via the
    // keyless vision gateway (image-less chat call), "auto" via the chain's
    // POST route. Small parallel pool, short per-model timeouts and a hard
    // overall bound, so a dead model can never stall the check.
    public static void checkModels(ModelCheckCallback callback) {
        new Thread(() -> {
            java.util.LinkedHashMap<String, Boolean> results = new java.util.LinkedHashMap<>();
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(4);
            try {
                java.util.ArrayList<java.util.concurrent.Future<Boolean>> futures = new java.util.ArrayList<>();
                for (String[] m : MODELS) {
                    final String id = m[0];
                    futures.add(pool.submit(() -> checkOneModel(id)));
                }
                long deadline = System.currentTimeMillis() + 60000L;
                for (int i = 0; i < MODELS.length; i++) {
                    boolean ok = false;
                    try {
                        long wait = deadline - System.currentTimeMillis();
                        if (wait > 0) {
                            ok = futures.get(i).get(wait, java.util.concurrent.TimeUnit.MILLISECONDS);
                        }
                    } catch (Throwable ignored) {
                    }
                    results.put(MODELS[i][0], ok);
                }
            } catch (Throwable ignored) {
            } finally {
                try {
                    pool.shutdownNow();
                } catch (Throwable ignored) {
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    callback.onResult(results);
                } catch (Throwable ignored) {
                }
            });
        }, "tensei-ai-check").start();
    }

    private static boolean checkOneModel(String id) {
        if (isVisionModel(id)) {
            return probeModel(GREX_POST_URL, GREX_VISION_MODELS[0]);
        }
        if (MODEL_AUTO.equals(id)) {
            return probeModel(POLL_POST_URL, "openai");
        }
        return probeModel(POLL_POST_URL, id);
    }

    // Tiny liveness probe: the same chat-completions payload shape as
    // chatCompletions, but with short timeouts. Green only on an HTTP 200
    // with a parseable, non-empty, non-error reply.
    private static boolean probeModel(String endpoint, String model) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(endpoint);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "TenseiGram/1.0");
            if (GEN_POST_URL.equals(endpoint)) {
                String pollKey = TenseiSecurity.getPollinationsKey();
                if (pollKey != null && !pollKey.isEmpty()) {
                    conn.setRequestProperty("Authorization", "Bearer " + pollKey);
                }
            }
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(9000);
            conn.setDoOutput(true);
            JSONObject message = new JSONObject();
            message.put("role", "user");
            message.put("content", "Hi");
            JSONArray messages = new JSONArray();
            messages.put(message);
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("messages", messages);
            body.put("referrer", "TenseiGram");
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            if (conn.getResponseCode() != 200) {
                return false;
            }
            String response = readAll(conn.getInputStream());
            if (response == null || response.isEmpty()) {
                return false;
            }
            JSONObject json = new JSONObject(response);
            if (json.has("error")) {
                return false;
            }
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                return false;
            }
            JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
            if (msg == null) {
                return false;
            }
            return !looksBroken(msg.optString("content", null));
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    // Reply-context ask: the prompt already contains the replied-to message's text
    // (and the user's instruction, if any). If imageBase64 (JPEG, base64) is not null,
    // the image is attached so a vision-capable model actually sees it.
    public static void askContext(String prompt, String imageBase64, String preferredModel, Callback callback) {
        askContext(prompt, imageBase64, preferredModel, null, callback);
    }

    // textFallbackPrompt: if an image was attached but every vision attempt
    // fails, this prompt may be answered by the text chain instead. It must NOT
    // claim an image is attached. Null = no text fallback: the caller gets
    // onError and stays quiet, rather than posting a text model's "I can't see
    // the attached image" as if it were a real AI reply (the v13.2.2 bug).
    public static void askContext(String prompt, String imageBase64, String preferredModel, String textFallbackPrompt, Callback callback) {
        runChain(prompt, imageBase64, preferredModel, true, textFallbackPrompt, callback);
    }

    private static void runChain(String prompt, String imageBase64, String preferredModel, boolean replyMode, String textFallbackPrompt, Callback callback) {
        final String model = preferredModel == null ? MODEL_AUTO : preferredModel;
        if (imageBase64 == null && (MODEL_AUTO.equals(model) || !isKnownModel(model))) {
            askLegacy(prompt, callback);
            return;
        }
        new Thread(() -> {
            String result = null;
            long deadline = System.currentTimeMillis() + (imageBase64 != null ? 60000L : 30000L);
            JSONObject system = replyMode ? replySystemMessage() : systemMessage();
            try {
                if (imageBase64 != null) {
                    // Vision requests go to the keyless GrexLabs gateway,
                    // whose ":free" vision models actually accept image input
                    // with no account or key. Pollinations must NOT be tried
                    // here: Classic's only anonymous model is text-only, yet
                    // it fluently answers "I can't see the attached image" -
                    // a well-formed reply that passes the broken-check and
                    // gets posted (the v13.2.2 bug) - and the current API
                    // requires a key after one teaser request (the v13.2.3
                    // silence). A saved text-only /aimodel choice is
                    // overridden for this request: a photo reply needs a
                    // vision model whatever the user's text default is.
                    for (String m : GREX_VISION_MODELS) {
                        if (System.currentTimeMillis() >= deadline) {
                            break;
                        }
                        result = chatCompletions(GREX_POST_URL, m, prompt, false, imageBase64, system);
                        if (!looksBroken(result)) {
                            break;
                        }
                        sleepQuiet(250L);
                    }
                    if (looksBroken(result) && System.currentTimeMillis() < deadline) {
                        result = chatCompletions(KILO_URL, FREE_MODELS[0], prompt, false, imageBase64, system);
                    }
                    if (looksBroken(result)) {
                        // Every vision route failed. Never degrade silently to
                        // the text chain with a prompt that claims the image is
                        // attached - answer from the honest text-only fallback
                        // prompt if the caller provided one, else fail quietly.
                        if (textFallbackPrompt != null) {
                            askLegacy(textFallbackPrompt, callback);
                        } else {
                            AndroidUtilities.runOnUIThread(() -> {
                                try {
                                    callback.onError();
                                } catch (Throwable ignored) {
                                }
                            });
                        }
                        return;
                    }
                } else {
                    result = chatCompletions(POLL_POST_URL, model, prompt, false, null, system);
                    if (looksBroken(result) && System.currentTimeMillis() < deadline) {
                        result = pollinationsAsk(prompt, model);
                    }
                }
                result = stripBranding(clean(result));
            } catch (Throwable t) {
                result = null;
            }
            if (!looksBroken(result)) {
                final String out = result;
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        callback.onResult(out.trim());
                    } catch (Throwable t) {
                        try {
                            callback.onError();
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } else if (imageBase64 != null) {
                // Image ask that produced nothing usable: same honesty rule as
                // in the vision branch - honest text fallback or onError,
                // never the text chain with the image-claiming prompt.
                if (textFallbackPrompt != null) {
                    askLegacy(textFallbackPrompt, callback);
                } else {
                    AndroidUtilities.runOnUIThread(() -> {
                        try {
                            callback.onError();
                        } catch (Throwable ignored) {
                        }
                    });
                }
            } else {
                // Graceful degradation: the plain-text failover chain still answers
                // from the text context (caption / message text / instruction).
                askLegacy(prompt, callback);
            }
        }, "tensei-ai-smart").start();
    }

    private static JSONObject replySystemMessage() {
        JSONObject sys = new JSONObject();
        try {
            sys.put("role", "system");
            sys.put("content", "You are writing a reply inside a Telegram chat on behalf of the user. "
                    + "You are given the message the user is replying to (its text and/or an attached image) "
                    + "and, optionally, the user's instruction for the reply. Follow the instruction together "
                    + "with the message content. Output ONLY the reply text, written as the user in a natural "
                    + "chat style, concise. No explanations, no surrounding quotes, no mention of instructions.");
        } catch (Exception ignored) {
        }
        return sys;
    }

    private static void askLegacy(String prompt, Callback callback) {
        new Thread(() -> {
            // Overall deadline so the UI can never hang silently: ~45s max, then onError.
            final long start = System.currentTimeMillis();
            final long deadline = start + 45000L;
            String result = null;
            try {
                // Fast path first: Pollinations GET plain (proven working, no 402).
                try {
                    result = pollinationsAsk(prompt, "openai");
                } catch (Throwable ignored) {
                }
                if (looksBroken(result) && System.currentTimeMillis() < deadline) {
                    for (String model : FREE_MODELS) {
                        if (!looksBroken(result) || System.currentTimeMillis() >= deadline) {
                            break;
                        }
                        try {
                            result = chatCompletions(KILO_URL, model, prompt, false);
                        } catch (Throwable ignored) {
                        }
                        sleepQuiet(250L);
                    }
                }
                if (looksBroken(result) && System.currentTimeMillis() < deadline) {
                    try {
                        result = chatCompletions(POLL_POST_URL, "openai", prompt, false);
                    } catch (Throwable ignored) {
                    }
                }
                if (looksBroken(result) && System.currentTimeMillis() < deadline) {
                    for (String pm : POLL_GET_MODELS) {
                        if (!looksBroken(result) || System.currentTimeMillis() >= deadline) {
                            break;
                        }
                        sleepQuiet(250L);
                        try {
                            result = pollinationsAsk(prompt, pm);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (looksBroken(result) && System.currentTimeMillis() < deadline) {
                    for (String model : DUCK_MODELS) {
                        if (!looksBroken(result) || System.currentTimeMillis() >= deadline) {
                            break;
                        }
                        sleepQuiet(250L);
                        try {
                            result = duckAsk(model, prompt);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                // Last-chance retry only if time remains (no long sleep).
                if (looksBroken(result) && deadline - System.currentTimeMillis() > 5000L) {
                    sleepQuiet(800L);
                    try {
                        result = pollinationsAsk(prompt, "openai");
                    } catch (Throwable ignored) {
                    }
                }
                result = stripBranding(clean(result));
            } catch (Throwable t) {
                result = null;
            }
            final String out = result;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (out != null && !out.trim().isEmpty()) {
                        callback.onResult(out.trim());
                    } else {
                        callback.onError();
                    }
                } catch (Throwable t) {
                    try {
                        callback.onError();
                    } catch (Throwable ignored) {
                    }
                }
            });
        }, "tensei-ai").start();
    }

    private static JSONObject systemMessage() {
        JSONObject sys = new JSONObject();
        try {
            java.text.SimpleDateFormat fmt =
                    new java.text.SimpleDateFormat("EEEE, MMMM d, yyyy", java.util.Locale.ENGLISH);
            String today = fmt.format(new java.util.Date());
            sys.put("role", "system");
            sys.put("content", "You are a helpful assistant inside the TenseiGram app. "
                    + "Today is " + today + ". "
                    + "Answer concisely for chat. Use **bold** for key terms sparingly, no # headers.");
        } catch (Exception e) {
            try {
                sys.put("role", "system");
                sys.put("content", "You are a helpful assistant. Answer concisely for chat.");
            } catch (Exception ignored) {
            }
        }
        return sys;
    }

    private static void sleepQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    private static String chatCompletions(String endpoint, String model, String prompt, boolean priv) {
        return chatCompletions(endpoint, model, prompt, priv, null, null);
    }

    // imageBase64 != null sends an OpenAI-style multimodal user message
    // (text + image_url data URL) so vision models can see the picture.
    // system != null overrides the default system message.
    private static String chatCompletions(String endpoint, String model, String prompt, boolean priv, String imageBase64, JSONObject system) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(endpoint);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "TenseiGram/1.0");
            if (GEN_POST_URL.equals(endpoint)) {
                // The gen API requires a key after a one-request anonymous
                // teaser; with no key shipped this stays anonymous, as before.
                String pollKey = TenseiSecurity.getPollinationsKey();
                if (pollKey != null && !pollKey.isEmpty()) {
                    conn.setRequestProperty("Authorization", "Bearer " + pollKey);
                }
            }
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(30000);
            conn.setDoOutput(true);

            JSONObject message = new JSONObject();
            message.put("role", "user");
            if (imageBase64 != null) {
                JSONArray parts = new JSONArray();
                JSONObject textPart = new JSONObject();
                textPart.put("type", "text");
                textPart.put("text", prompt);
                parts.put(textPart);
                JSONObject imagePart = new JSONObject();
                imagePart.put("type", "image_url");
                JSONObject imageUrl = new JSONObject();
                imageUrl.put("url", "data:image/jpeg;base64," + imageBase64);
                imagePart.put("image_url", imageUrl);
                parts.put(imagePart);
                message.put("content", parts);
            } else {
                message.put("content", prompt);
            }
            JSONArray messages = new JSONArray();
            messages.put(system != null ? system : systemMessage());
            messages.put(message);
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("messages", messages);
            body.put("referrer", "TenseiGram");
            if (priv) {
                body.put("private", true);
            }

            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }

            if (conn.getResponseCode() != 200) {
                return null;
            }
            String response = readAll(conn.getInputStream());
            if (response == null || response.isEmpty()) {
                return null;
            }
            JSONObject json = new JSONObject(response);
            if (json.has("error")) {
                return null;
            }
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                return null;
            }
            JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
            if (msg == null) {
                return null;
            }
            String content = msg.optString("content", null);
            if (content == null || content.trim().isEmpty()) {
                return null;
            }
            return content;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String clean(String s) {
        if (s == null) {
            return null;
        }
        try {
            s = s.replaceAll("(?s)<think>.*?</think>", "").trim();
        } catch (Throwable ignored) {
        }
        return s;
    }

    private static String stripBranding(String s) {
        if (s == null) {
            return null;
        }
        try {
            String[] lines = s.split("\n");
            StringBuilder sb = new StringBuilder();
            for (String ln : lines) {
                String t = ln.trim();
                String low = t.toLowerCase(java.util.Locale.ENGLISH);
                if (low.contains("pollinat") || low.contains("kofi") || low.contains("support our mission") || low.contains("powered by") || low.contains("keep ai accessible")) {
                    continue;
                }
                if (t.indexOf(0x1F338) >= 0) {
                    continue;
                }
                if (t.equals("---") || t.equals("***") || t.equals("___") || (t.length() == 1 && t.charAt(0) == 0x25BC)) {
                    continue;
                }
                sb.append(ln).append("\n");
            }
            String o = sb.toString();
            o = o.replaceAll("[\\x{25BC}\\x{1F338}]", "");
            o = o.replaceAll("(?i)\\[support our mission\\]\\([^\\)]*\\)", "");
            o = o.replaceAll("(?i)https?://pollinations\\.ai[^\\s\\)]*", "");
            o = o.replaceAll("\n{3,}", "\n\n").trim();
            o = o.replaceAll("(?m)^---\\s*$", "").trim();
            return o;
        } catch (Throwable ignored) {
            return s;
        }
    }

    private static String headerIgnoreCase(HttpURLConnection conn, String name) {
        try {
            java.util.Map<String, java.util.List<String>> map = conn.getHeaderFields();
            if (map != null) {
                for (java.util.Map.Entry<String, java.util.List<String>> e : map.entrySet()) {
                    if (e.getKey() != null && e.getKey().equalsIgnoreCase(name)) {
                        java.util.List<String> v = e.getValue();
                        if (v != null && !v.isEmpty()) {
                            return v.get(0);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String duckToken(String host) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(host + "/duckchat/v1/status");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("x-vqd-accept", "1");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            conn.setRequestProperty("Origin", "https://duck.ai");
            conn.setRequestProperty("Referer", "https://duck.ai/");
            conn.setRequestProperty("Accept", "*/*");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.connect();
            int code = conn.getResponseCode();
            if (code != 200 && code != 202) {
                return null;
            }
            // Duck rotated header names: x-vqd-4 (old) -> x-vqd-hash-1 (new). Accept either.
            String tok = headerIgnoreCase(conn, "x-vqd-4");
            if (tok == null || tok.isEmpty()) {
                tok = headerIgnoreCase(conn, "x-vqd-hash-1");
            }
            if (tok == null || tok.isEmpty()) {
                tok = headerIgnoreCase(conn, "x-vqd-hash");
            }
            return tok;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String duckAsk(String model, String prompt) {
        for (String host : DUCK_HOSTS) {
            String out = duckChatOnce(host, model, prompt);
            if (out == null) {
                sleepQuiet(800L);
                out = duckChatOnce(host, model, prompt);
            }
            if (out != null && !out.isEmpty()) {
                return out;
            }
        }
        return null;
    }

    private static String duckChatOnce(String host, String model, String prompt) {
        HttpURLConnection conn = null;
        try {
            String token = duckToken(host);
            if (token == null || token.isEmpty()) {
                return null;
            }
            URL url = new URL(host + "/duckchat/v1/chat");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "text/event-stream");
            conn.setRequestProperty("x-vqd-4", token);
            conn.setRequestProperty("x-vqd-hash-1", token);
            conn.setRequestProperty("Origin", "https://duck.ai");
            conn.setRequestProperty("Referer", "https://duck.ai/");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(30000);
            conn.setDoOutput(true);
            JSONObject message = new JSONObject();
            message.put("role", "user");
            message.put("content", prompt);
            JSONArray messages = new JSONArray();
            messages.put(message);
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("messages", messages);
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            if (conn.getResponseCode() != 200) {
                return null;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data: ")) {
                    continue;
                }
                String data = line.substring(6).trim();
                if (data.equals("[DONE]") || data.isEmpty()) {
                    continue;
                }
                try {
                    JSONObject chunk = new JSONObject(data);
                    String piece = chunk.optString("message", null);
                    if (piece != null && !piece.isEmpty()) {
                        sb.append(piece);
                    }
                } catch (Throwable ignored) {
                }
                if (sb.length() > 8000) {
                    break;
                }
            }
            String out = sb.toString().trim();
            if (looksBroken(out)) {
                return null;
            }
            return out;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String pollinationsAsk(String prompt, String model) {
        // Pollinations paywalls some combos (e.g. encoded '?' + ?model=openai => 402,
        // and &system=... => 402). Plain GET with no model is most reliable (200 even with '?').
        // Try: 1) plain (no model)  2) ?model=openai  3) ?-stripped + ?model=openai
        String encPrompt;
        String encModel;
        try {
            encPrompt = URLEncoder.encode(prompt, "UTF-8").replace("+", "%20");
            encModel = URLEncoder.encode(model, "UTF-8");
        } catch (Exception e) {
            return null;
        }
        String promptNoQ = prompt.replace("?", "").trim();
        String encPromptNoQ;
        try {
            encPromptNoQ = URLEncoder.encode(promptNoQ.isEmpty() ? prompt : promptNoQ, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            encPromptNoQ = encPrompt;
        }
        String[] urlVariants = new String[]{
                POLL_GET_BASE + encPrompt,
                POLL_GET_BASE + encPrompt + "?model=" + encModel,
                POLL_GET_BASE + encPromptNoQ + "?model=" + encModel
        };
        for (String urlStr : urlVariants) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Accept", "text/plain");
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(20000);
                if (conn.getResponseCode() != 200) {
                    continue;
                }
                String response = readAll(conn.getInputStream());
                if (looksBroken(response)) {
                    continue;
                }
                return response.trim();
            } catch (Exception e) {
                continue;
            } finally {
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static String readAll(InputStream in) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = reader.read(buf)) != -1) {
            sb.append(buf, 0, n);
            if (sb.length() > 8000) {
                break;
            }
        }
        return sb.toString();
    }
}
