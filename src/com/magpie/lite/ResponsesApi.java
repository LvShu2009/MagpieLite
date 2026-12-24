package com.magpie.lite;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * OpenAI Responses API (/responses) 与 Chat Completions (/chat/completions) 之间的转换。
 * 用于支持 ChatGPT 订阅、Grok 订阅，以及供应商的“Response API”开关。
 */
public class ResponsesApi {

    public static class ToolCall {
        int index;
        String id = "";
        String name = "";
        StringBuilder args = new StringBuilder();
        boolean argsEmitted = false;
        boolean added = false;
    }

    // ---------- request: chat completions -> responses ----------

    public static JSONObject buildRequest(JSONObject chat, Providers.Provider p) {
        JSONObject req = new JSONObject();
        boolean codex = "chatgpt".equals(p.authType);
        boolean grok = "grok".equals(p.authType);
        try {
            req.put("model", chat.optString("model", ""));
            req.put("stream", true);
            req.put("store", false);
            if (!codex) {
                if (chat.has("temperature")) req.put("temperature", chat.opt("temperature"));
                if (chat.has("top_p")) req.put("top_p", chat.opt("top_p"));
                long mt = chat.optLong("max_completion_tokens", chat.optLong("max_tokens", 0));
                if (mt > 0) req.put("max_output_tokens", mt);
            }
            String effort = chat.optString("reasoning_effort", "");
            if (effort.isEmpty()) {
                JSONObject rz = chat.optJSONObject("reasoning");
                if (rz != null) effort = rz.optString("effort", "");
            }
            String mapped = mapEffort(effort, codex, grok, chat.optString("model", ""));
            if (mapped != null && !mapped.isEmpty()) {
                JSONObject reasoning = new JSONObject();
                reasoning.put("effort", mapped);
                if (!grok) reasoning.put("summary", "auto");
                req.put("reasoning", reasoning);
            }
            boolean includeEncrypted = codex || grok || (mapped != null && !mapped.isEmpty());
            if (includeEncrypted) {
                JSONArray inc = new JSONArray();
                inc.put("reasoning.encrypted_content");
                req.put("include", inc);
            }

            String instructions = "";
            JSONArray input = new JSONArray();
            JSONArray messages = chat.optJSONArray("messages");
            if (messages != null) {
                for (int i = 0; i < messages.length(); i++) {
                    JSONObject m = messages.optJSONObject(i);
                    if (m == null) continue;
                    String role = m.optString("role", "user");
                    if ("system".equals(role) || "developer".equals(role)) {
                        String text = contentText(m.opt("content"));
                        if (text.isEmpty()) continue;
                        if (codex) {
                            input.put(msgItem("developer", text));
                        } else if (grok) {
                            input.put(msgItem("system", text));
                        } else {
                            if (!instructions.isEmpty()) instructions += "\n";
                            instructions += text;
                        }
                    } else if ("user".equals(role)) {
                        addUserItem(input, m.opt("content"));
                    } else if ("assistant".equals(role)) {
                        String text = contentText(m.opt("content"));
                        if (!text.isEmpty()) input.put(msgItem("assistant", text));
                        JSONArray tcs = m.optJSONArray("tool_calls");
                        if (tcs != null) {
                            for (int t = 0; t < tcs.length(); t++) {
                                JSONObject tc = tcs.optJSONObject(t);
                                if (tc == null) continue;
                                JSONObject fn = tc.optJSONObject("function");
                                String name = fn == null ? "" : fn.optString("name", "");
                                String args = fn == null ? "{}" : fn.optString("arguments", "{}");
                                JSONObject item = new JSONObject();
                                item.put("type", "function_call");
                                item.put("call_id", tc.optString("id", ""));
                                item.put("name", name);
                                item.put("arguments", args);
                                input.put(item);
                            }
                        }
                    } else if ("tool".equals(role) || "function".equals(role)) {
                        JSONObject item = new JSONObject();
                        item.put("type", "function_call_output");
                        item.put("call_id", m.optString("tool_call_id", ""));
                        item.put("output", contentText(m.opt("content")));
                        input.put(item);
                    }
                }
            }
            req.put("input", input);
            if (!instructions.isEmpty()) req.put("instructions", instructions);

            // tools
            JSONArray tools = chat.optJSONArray("tools");
            if (tools != null && tools.length() > 0) {
                JSONArray out = new JSONArray();
                for (int i = 0; i < tools.length(); i++) {
                    JSONObject t = tools.optJSONObject(i);
                    if (t == null) continue;
                    JSONObject fn = t.optJSONObject("function");
                    if (fn == null) continue;
                    JSONObject o = new JSONObject();
                    o.put("type", "function");
                    o.put("name", fn.optString("name", ""));
                    if (fn.has("description")) o.put("description", fn.opt("description"));
                    if (fn.has("parameters")) o.put("parameters", fn.opt("parameters"));
                    // Responses API 不传 strict 时默认严格模式，会把可选字段全变必填
                    o.put("strict", false);
                    out.put(o);
                }
                if (out.length() > 0) req.put("tools", out);
            }
            Object choice = chat.opt("tool_choice");
            if (choice != null) {
                if (choice instanceof String) {
                    req.put("tool_choice", choice);
                } else if (choice instanceof JSONObject) {
                    JSONObject c = (JSONObject) choice;
                    JSONObject fn = c.optJSONObject("function");
                    if (fn != null) {
                        JSONObject o = new JSONObject();
                        o.put("type", "function");
                        o.put("name", fn.optString("name", ""));
                        req.put("tool_choice", o);
                    }
                }
            }
            if (!codex && chat.has("prompt_cache_key")) req.put("prompt_cache_key", chat.opt("prompt_cache_key"));
        } catch (Exception ignored) {}
        return req;
    }

    private static JSONObject msgItem(String role, String text) throws Exception {
        JSONObject item = new JSONObject();
        item.put("role", role);
        item.put("content", text);
        return item;
    }

    private static void addUserItem(JSONArray input, Object content) throws Exception {
        if (content instanceof String) {
            input.put(msgItem("user", (String) content));
            return;
        }
        if (!(content instanceof JSONArray)) {
            String t = contentText(content);
            if (!t.isEmpty()) input.put(msgItem("user", t));
            return;
        }
        JSONArray arr = (JSONArray) content;
        JSONArray parts = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject part = arr.optJSONObject(i);
            if (part == null) continue;
            String type = part.optString("type", "");
            if ("text".equals(type) || "input_text".equals(type)) {
                JSONObject o = new JSONObject();
                o.put("type", "input_text");
                o.put("text", part.optString("text", ""));
                parts.put(o);
            } else if ("image_url".equals(type) || "input_image".equals(type)) {
                Object iu = part.opt("image_url");
                String url = iu instanceof JSONObject ? ((JSONObject) iu).optString("url", "") : String.valueOf(iu);
                JSONObject o = new JSONObject();
                o.put("type", "input_image");
                o.put("image_url", url);
                parts.put(o);
            }
        }
        JSONObject item = new JSONObject();
        item.put("role", "user");
        if (parts.length() == 1 && "input_text".equals(parts.optJSONObject(0).optString("type", ""))) {
            item.put("content", parts.optJSONObject(0).optString("text", ""));
        } else {
            item.put("content", parts);
        }
        input.put(item);
    }

    private static String contentText(Object content) {
        if (content == null || content == JSONObject.NULL) return "";
        if (content instanceof String) return (String) content;
        if (content instanceof JSONArray) {
            JSONArray arr = (JSONArray) content;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject part = arr.optJSONObject(i);
                if (part == null) {
                    String s = String.valueOf(arr.opt(i));
                    if (!s.isEmpty()) { if (sb.length() > 0) sb.append("\n"); sb.append(s); }
                    continue;
                }
                if (part.has("text")) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append(part.optString("text", ""));
                }
            }
            return sb.toString();
        }
        return content.toString();
    }

    private static String mapEffort(String effort, boolean codex, boolean grok, String model) {
        if (effort == null) return "";
        String e = effort.trim().toLowerCase(Locale.ROOT);
        if (e.isEmpty() || "auto".equals(e)) return "";
        if ("none".equals(e)) e = "off";
        if (codex) {
            if ("off".equals(e)) return "";
            return e;
        }
        if (grok) {
            if ("off".equals(e)) return "none";
            if ("max".equals(e) || "xhigh".equals(e)) {
                return model.toLowerCase(Locale.ROOT).contains("grok-4.6") ? "xhigh" : "high";
            }
            return e;
        }
        return "off".equals(e) ? "" : e;
    }

    // ---------- response aggregation ----------

    public static JSONObject toChatCompletion(JSONObject response) {
        JSONObject out = new JSONObject();
        StringBuilder text = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        JSONArray toolCalls = new JSONArray();
        try {
            JSONArray output = response.optJSONArray("output");
            if (output != null) {
                for (int i = 0; i < output.length(); i++) {
                    JSONObject item = output.optJSONObject(i);
                    if (item == null) continue;
                    String type = item.optString("type", "");
                    if ("message".equals(type)) {
                        JSONArray content = item.optJSONArray("content");
                        if (content != null) {
                            for (int c = 0; c < content.length(); c++) {
                                JSONObject part = content.optJSONObject(c);
                                if (part != null && ("output_text".equals(part.optString("type", "")) || part.has("text"))) {
                                    text.append(part.optString("text", ""));
                                }
                            }
                        }
                    } else if ("reasoning".equals(type)) {
                        JSONArray summary = item.optJSONArray("summary");
                        if (summary != null) {
                            for (int c = 0; c < summary.length(); c++) {
                                JSONObject part = summary.optJSONObject(c);
                                if (part != null) reasoning.append(part.optString("text", ""));
                            }
                        }
                        JSONArray content = item.optJSONArray("content");
                        if (content != null) {
                            for (int c = 0; c < content.length(); c++) {
                                JSONObject part = content.optJSONObject(c);
                                if (part != null) reasoning.append(part.optString("text", ""));
                            }
                        }
                    } else if ("function_call".equals(type)) {
                        JSONObject tc = new JSONObject();
                        tc.put("id", item.optString("call_id", item.optString("id", "")));
                        tc.put("type", "function");
                        JSONObject fn = new JSONObject();
                        fn.put("name", item.optString("name", ""));
                        fn.put("arguments", item.optString("arguments", ""));
                        tc.put("function", fn);
                        toolCalls.put(tc);
                    }
                }
            }
            out.put("id", response.optString("id", "chatcmpl-" + System.currentTimeMillis()));
            out.put("object", "chat.completion");
            out.put("created", System.currentTimeMillis() / 1000);
            out.put("model", response.optString("model", ""));
            JSONArray choices = new JSONArray();
            JSONObject choice = new JSONObject();
            choice.put("index", 0);
            JSONObject message = new JSONObject();
            message.put("role", "assistant");
            message.put("content", text.length() > 0 ? text.toString() : JSONObject.NULL);
            if (reasoning.length() > 0) message.put("reasoning_content", reasoning.toString());
            if (toolCalls.length() > 0) message.put("tool_calls", toolCalls);
            choice.put("message", message);
            choice.put("finish_reason", finishReason(response, toolCalls.length() > 0));
            choices.put(choice);
            out.put("choices", choices);
            out.put("usage", usageOf(response.optJSONObject("usage")));
        } catch (Exception ignored) {}
        return out;
    }

    private static String finishReason(JSONObject response, boolean hasTools) {
        if (hasTools) return "tool_calls";
        String status = response == null ? "" : response.optString("status", "");
        if ("incomplete".equals(status)) {
            JSONObject inc = response.optJSONObject("incomplete_details");
            String reason = inc == null ? "" : inc.optString("reason", "");
            if (reason.contains("max_output_tokens")) return "length";
        }
        return "stop";
    }

    private static JSONObject usageOf(JSONObject u) throws Exception {
        JSONObject out = new JSONObject();
        if (u == null) {
            out.put("prompt_tokens", 0);
            out.put("completion_tokens", 0);
            out.put("total_tokens", 0);
            return out;
        }
        long in = u.optLong("input_tokens", 0);
        long outTok = u.optLong("output_tokens", 0);
        out.put("prompt_tokens", in);
        out.put("completion_tokens", outTok);
        out.put("total_tokens", u.optLong("total_tokens", in + outTok));
        JSONObject inD = u.optJSONObject("input_tokens_details");
        if (inD != null) {
            JSONObject d = new JSONObject();
            d.put("cached_tokens", inD.optLong("cached_tokens", 0));
            out.put("prompt_tokens_details", d);
        }
        JSONObject outD = u.optJSONObject("output_tokens_details");
        if (outD != null) {
            JSONObject d = new JSONObject();
            d.put("reasoning_tokens", outD.optLong("reasoning_tokens", 0));
            out.put("completion_tokens_details", d);
        }
        return out;
    }

    // ---------- streaming decoder: responses SSE -> chat.completion.chunk ----------

    public static class StreamDecoder {
        private final Providers.Provider provider;
        private final List<ToolCall> tools = new ArrayList<>();
        private final Map<String, ToolCall> byItem = new LinkedHashMap<>();
        private final Map<String, ToolCall> byCall = new LinkedHashMap<>();
        private final Map<Integer, ToolCall> byOutputIndex = new LinkedHashMap<>();
        private final StringBuilder content = new StringBuilder();
        private final StringBuilder reasoning = new StringBuilder();
        private String id = "";
        private String model = "";
        private long created = 0;
        private long promptTokens = 0, completionTokens = 0, totalTokens = 0, cachedTokens = 0, reasoningTokens = 0;
        private boolean finished = false;
        private boolean roleSent = false;
        private String finishReason = "stop";

        public StreamDecoder(Providers.Provider p) { this.provider = p; }

        public boolean isFinished() { return finished; }
        public String getId() { return id; }
        public String getModel() { return model; }

        public List<JSONObject> feed(JSONObject ev) throws Exception {
            List<JSONObject> out = new ArrayList<>();
            if (ev == null) return out;
            String type = ev.optString("type", "");
            if (type.isEmpty()) return out;
            if ("response.created".equals(type) || "response.in_progress".equals(type)) {
                JSONObject resp = ev.optJSONObject("response");
                if (resp != null) {
                    String rid = resp.optString("id", "");
                    String rmodel = resp.optString("model", "");
                    if (!rid.isEmpty()) id = rid;
                    if (!rmodel.isEmpty()) model = rmodel;
                }
                return out;
            }
            if ("response.output_text.delta".equals(type)) {
                String d = ev.optString("delta", ev.optString("text", ""));
                if (!d.isEmpty()) {
                    content.append(d);
                    out.add(deltaChunk(textDelta(d)));
                }
            } else if ("response.reasoning_summary_text.delta".equals(type) || "response.reasoning_text.delta".equals(type)) {
                String d = ev.optString("delta", "");
                if (!d.isEmpty()) {
                    reasoning.append(d);
                    JSONObject delta = new JSONObject();
                    delta.put("reasoning_content", d);
                    out.add(deltaChunk(delta));
                }
            } else if ("response.output_item.added".equals(type)) {
                JSONObject item = ev.optJSONObject("item");
                if (item != null && "function_call".equals(item.optString("type", ""))) {
                    ToolCall tc = newTool(item, ev.optInt("output_index", -1));
                    JSONObject delta = new JSONObject();
                    JSONArray arr = new JSONArray();
                    JSONObject d = new JSONObject();
                    d.put("index", tc.index);
                    if (!tc.id.isEmpty()) d.put("id", tc.id);
                    d.put("type", "function");
                    JSONObject fn = new JSONObject();
                    fn.put("name", tc.name);
                    fn.put("arguments", "");
                    d.put("function", fn);
                    arr.put(d);
                    delta.put("tool_calls", arr);
                    tc.added = true;
                    out.add(deltaChunk(delta));
                }
            } else if ("response.function_call_arguments.delta".equals(type)) {
                ToolCall tc = resolve(ev);
                if (tc != null) {
                    String d = ev.optString("delta", "");
                    if (!d.isEmpty()) {
                        tc.args.append(d);
                        tc.argsEmitted = true;
                        out.add(deltaChunk(toolDelta(tc.index, null, d)));
                    }
                    if (!tc.added) {
                        JSONObject head = new JSONObject();
                        JSONArray arr = new JSONArray();
                        JSONObject d2 = new JSONObject();
                        d2.put("index", tc.index);
                        d2.put("id", tc.id);
                        d2.put("type", "function");
                        JSONObject fn = new JSONObject();
                        fn.put("name", tc.name);
                        fn.put("arguments", "");
                        d2.put("function", fn);
                        arr.put(d2);
                        head.put("tool_calls", arr);
                        out.add(0, deltaChunk(head));
                        tc.added = true;
                    }
                }
            } else if ("response.function_call_arguments.done".equals(type)) {
                ToolCall tc = resolve(ev);
                if (tc != null && !tc.argsEmitted) {
                    String full = ev.optString("arguments", tc.args.toString());
                    if (!full.isEmpty()) {
                        tc.args = new StringBuilder(full);
                        tc.argsEmitted = true;
                        out.add(deltaChunk(toolDelta(tc.index, null, full)));
                    }
                }
            } else if ("response.output_item.done".equals(type)) {
                JSONObject item = ev.optJSONObject("item");
                if (item != null && "function_call".equals(item.optString("type", ""))) {
                    ToolCall tc = resolve(ev);
                    if (tc == null) tc = byCall.get(item.optString("call_id", ""));
                    if (tc != null && !tc.argsEmitted) {
                        String full = item.optString("arguments", "");
                        if (!full.isEmpty()) {
                            tc.args = new StringBuilder(full);
                            tc.argsEmitted = true;
                            out.add(deltaChunk(toolDelta(tc.index, null, full)));
                        }
                    }
                }
            } else if ("response.completed".equals(type) || "response.incomplete".equals(type)) {
                JSONObject resp = ev.optJSONObject("response");
                if (resp != null) {
                    id = resp.optString("id", id);
                    model = resp.optString("model", model);
                    JSONObject u = resp.optJSONObject("usage");
                    if (u != null) {
                        promptTokens = u.optLong("input_tokens", promptTokens);
                        completionTokens = u.optLong("output_tokens", completionTokens);
                        totalTokens = u.optLong("total_tokens", promptTokens + completionTokens);
                        JSONObject inD = u.optJSONObject("input_tokens_details");
                        if (inD != null) cachedTokens = inD.optLong("cached_tokens", cachedTokens);
                        JSONObject outD = u.optJSONObject("output_tokens_details");
                        if (outD != null) reasoningTokens = outD.optLong("reasoning_tokens", reasoningTokens);
                    }
                    // 有些兼容网关只给 completed 里的完整 output，没有 delta 事件；补发一次。
                    JSONArray output = resp.optJSONArray("output");
                    if (output != null) {
                        StringBuilder fallbackText = new StringBuilder();
                        StringBuilder fallbackReasoning = new StringBuilder();
                        for (int i = 0; i < output.length(); i++) {
                            JSONObject item = output.optJSONObject(i);
                            if (item == null) continue;
                            String t = item.optString("type", "");
                            if ("message".equals(t)) {
                                JSONArray cs = item.optJSONArray("content");
                                if (cs != null) for (int c = 0; c < cs.length(); c++) {
                                    JSONObject part = cs.optJSONObject(c);
                                    if (part != null && ("output_text".equals(part.optString("type", "")) || part.has("text"))) {
                                        fallbackText.append(part.optString("text", ""));
                                    }
                                }
                            } else if ("reasoning".equals(t)) {
                                JSONArray sm = item.optJSONArray("summary");
                                if (sm != null) for (int c = 0; c < sm.length(); c++) {
                                    JSONObject part = sm.optJSONObject(c);
                                    if (part != null) fallbackReasoning.append(part.optString("text", ""));
                                }
                            } else if ("function_call".equals(t)) {
                                ToolCall tc = byCall.get(item.optString("call_id", ""));
                                if (tc == null) {
                                    tc = newTool(item, -1);
                                    JSONObject delta = new JSONObject();
                                    JSONArray arr = new JSONArray();
                                    JSONObject d = new JSONObject();
                                    d.put("index", tc.index);
                                    d.put("id", tc.id);
                                    d.put("type", "function");
                                    JSONObject fn = new JSONObject();
                                    fn.put("name", tc.name);
                                    fn.put("arguments", "");
                                    d.put("function", fn);
                                    arr.put(d);
                                    delta.put("tool_calls", arr);
                                    out.add(deltaChunk(delta));
                                    tc.added = true;
                                }
                                if (!tc.argsEmitted) {
                                    String full = item.optString("arguments", "");
                                    if (!full.isEmpty()) {
                                        tc.args = new StringBuilder(full);
                                        tc.argsEmitted = true;
                                        out.add(deltaChunk(toolDelta(tc.index, null, full)));
                                    }
                                }
                            }
                        }
                        if (content.length() == 0 && fallbackText.length() > 0) {
                            content.append(fallbackText);
                            JSONObject delta = new JSONObject();
                            delta.put("content", fallbackText.toString());
                            out.add(deltaChunk(delta));
                        }
                        if (reasoning.length() == 0 && fallbackReasoning.length() > 0) {
                            reasoning.append(fallbackReasoning);
                            JSONObject delta = new JSONObject();
                            delta.put("reasoning_content", fallbackReasoning.toString());
                            out.add(deltaChunk(delta));
                        }
                    }
                    finishReason = tools.isEmpty() ? finishReason(resp, false) : "tool_calls";
                }
                finished = true;
                JSONObject delta = new JSONObject();
                JSONObject chunk = baseChunk();
                JSONArray choices = new JSONArray();
                JSONObject choice = new JSONObject();
                choice.put("index", 0);
                choice.put("delta", delta);
                choice.put("finish_reason", finishReason);
                choices.put(choice);
                chunk.put("choices", choices);
                chunk.put("usage", usage());
                out.add(chunk);
            } else if ("response.failed".equals(type) || "error".equals(type)) {
                JSONObject resp = ev.optJSONObject("response");
                JSONObject err = resp == null ? ev.optJSONObject("error") : resp.optJSONObject("error");
                String msg = err == null ? ev.toString() : err.optString("message", err.toString());
                throw new Exception("Responses API error: " + msg);
            }
            return out;
        }

        private ToolCall resolve(JSONObject ev) {
            String itemId = ev.optString("item_id", "");
            if (!itemId.isEmpty() && byItem.containsKey(itemId)) return byItem.get(itemId);
            String callId = ev.optString("call_id", "");
            if (!callId.isEmpty() && byCall.containsKey(callId)) return byCall.get(callId);
            int oi = ev.optInt("output_index", Integer.MIN_VALUE);
            if (oi != Integer.MIN_VALUE && byOutputIndex.containsKey(oi)) return byOutputIndex.get(oi);
            return null;
        }

        private ToolCall newTool(JSONObject item, int outputIndex) {
            ToolCall tc = new ToolCall();
            tc.index = tools.size();
            tc.id = item.optString("call_id", item.optString("id", ""));
            tc.name = item.optString("name", "");
            String initial = item.optString("arguments", "");
            if (!initial.isEmpty()) tc.args.append(initial);
            String itemId = item.optString("id", "");
            if (!itemId.isEmpty()) byItem.put(itemId, tc);
            if (!tc.id.isEmpty()) byCall.put(tc.id, tc);
            if (outputIndex >= 0) byOutputIndex.put(outputIndex, tc);
            tools.add(tc);
            return tc;
        }

        private JSONObject textDelta(String s) throws Exception {
            JSONObject d = new JSONObject();
            d.put("content", s);
            return d;
        }

        private JSONObject toolDelta(int index, String id, String args) throws Exception {
            JSONObject delta = new JSONObject();
            JSONArray arr = new JSONArray();
            JSONObject d = new JSONObject();
            d.put("index", index);
            if (id != null) d.put("id", id);
            d.put("type", "function");
            JSONObject fn = new JSONObject();
            fn.put("arguments", args);
            d.put("function", fn);
            arr.put(d);
            delta.put("tool_calls", arr);
            return delta;
        }

        private JSONObject deltaChunk(JSONObject delta) throws Exception {
            JSONObject chunk = baseChunk();
            if (!roleSent) {
                delta.put("role", "assistant");
                roleSent = true;
            }
            JSONArray choices = new JSONArray();
            JSONObject choice = new JSONObject();
            choice.put("index", 0);
            choice.put("delta", delta);
            choice.put("finish_reason", JSONObject.NULL);
            choices.put(choice);
            chunk.put("choices", choices);
            return chunk;
        }

        private JSONObject baseChunk() throws Exception {
            JSONObject chunk = new JSONObject();
            chunk.put("id", id.isEmpty() ? "chatcmpl-" + System.currentTimeMillis() : id);
            chunk.put("object", "chat.completion.chunk");
            chunk.put("created", created == 0 ? System.currentTimeMillis() / 1000 : created);
            chunk.put("model", model.isEmpty() ? (provider == null ? "" : provider.baseUrl) : model);
            return chunk;
        }

        private JSONObject usage() throws Exception {
            JSONObject out = new JSONObject();
            out.put("prompt_tokens", promptTokens);
            out.put("completion_tokens", completionTokens);
            out.put("total_tokens", totalTokens == 0 ? promptTokens + completionTokens : totalTokens);
            if (cachedTokens > 0) {
                JSONObject d = new JSONObject();
                d.put("cached_tokens", cachedTokens);
                out.put("prompt_tokens_details", d);
            }
            if (reasoningTokens > 0) {
                JSONObject d = new JSONObject();
                d.put("reasoning_tokens", reasoningTokens);
                out.put("completion_tokens_details", d);
            }
            return out;
        }

        public JSONObject aggregate() {
            JSONObject out = new JSONObject();
            try {
                out.put("id", id.isEmpty() ? "chatcmpl-" + System.currentTimeMillis() : id);
                out.put("object", "chat.completion");
                out.put("created", created == 0 ? System.currentTimeMillis() / 1000 : created);
                out.put("model", model);
                JSONArray choices = new JSONArray();
                JSONObject choice = new JSONObject();
                choice.put("index", 0);
                JSONObject msg = new JSONObject();
                msg.put("role", "assistant");
                msg.put("content", content.length() > 0 ? content.toString() : JSONObject.NULL);
                if (reasoning.length() > 0) msg.put("reasoning_content", reasoning.toString());
                if (!tools.isEmpty()) {
                    JSONArray tcs = new JSONArray();
                    for (ToolCall tc : tools) {
                        JSONObject t = new JSONObject();
                        t.put("id", tc.id);
                        t.put("type", "function");
                        JSONObject fn = new JSONObject();
                        fn.put("name", tc.name);
                        fn.put("arguments", tc.args.toString());
                        t.put("function", fn);
                        tcs.put(t);
                    }
                    msg.put("tool_calls", tcs);
                }
                choice.put("message", msg);
                choice.put("finish_reason", finishReason);
                choices.put(choice);
                out.put("choices", choices);
                out.put("usage", usage());
            } catch (Exception ignored) {}
            return out;
        }
    }
}
