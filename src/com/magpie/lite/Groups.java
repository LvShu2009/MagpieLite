package com.magpie.lite;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Groups {
    public static class Group {
        public String id = "";
        public String name = "";
        public List<String> targets = new ArrayList<>();
        public boolean enabled = true;
    }

    public static List<Group> load(Context c) {
        try {
            return fromJson(Prefs.groupsJson(c));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static void save(Context c, List<Group> list) {
        Prefs.setGroupsJson(c, toJson(list));
    }

    public static String toJson(List<Group> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Group g : list) {
                JSONObject o = new JSONObject();
                o.put("id", g.id);
                o.put("name", g.name);
                JSONArray ts = new JSONArray();
                for (String t : g.targets) ts.put(t);
                o.put("targets", ts);
                o.put("enabled", g.enabled);
                arr.put(o);
            }
            return arr.toString(2);
        } catch (JSONException e) {
            return "[]";
        }
    }

    public static List<Group> fromJson(String s) throws JSONException {
        List<Group> list = new ArrayList<>();
        if (s == null) return list;
        s = s.trim();
        if (s.isEmpty()) return list;
        JSONArray arr = new JSONArray(s);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Group g = new Group();
            g.id = o.optString("id", "");
            g.name = o.optString("name", g.id);
            JSONArray ts = o.optJSONArray("targets");
            if (ts != null) {
                for (int j = 0; j < ts.length(); j++) {
                    String t = ts.optString(j, "").trim();
                    if (!t.isEmpty()) g.targets.add(t);
                }
            }
            g.enabled = o.optBoolean("enabled", true);
            if (!g.id.isEmpty()) list.add(g);
        }
        return list;
    }
}
