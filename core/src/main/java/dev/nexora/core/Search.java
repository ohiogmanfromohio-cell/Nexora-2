package dev.nexora.core;

import java.util.*;

public final class Search {
    /** setting is null when the module itself matched. */
    public static final class Result {
        private final Module module;
        private final Setting setting;
        private final int rank;
        Result(Module module, Setting setting, int rank) { this.module = module; this.setting = setting; this.rank = rank; }
        public Module module() { return module; }
        public Setting setting() { return setting; }
        public int rank() { return rank; }
    }

    public static List<Result> find(Modules modules, String query, int limit) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return Collections.emptyList();
        List<Result> out = new ArrayList<>();
        for (Module m : modules.all()) {
            String n = m.name.toLowerCase(Locale.ROOT);
            if (n.startsWith(q)) out.add(new Result(m, null, 0));
            else if (n.contains(q)) out.add(new Result(m, null, 1));
            else if (m.description.toLowerCase(Locale.ROOT).contains(q)) out.add(new Result(m, null, 2));
            for (Setting s : m.settings)
                if (s.isVisible() && s.name.toLowerCase(Locale.ROOT).contains(q)) out.add(new Result(m, s, 3));
        }
        out.sort(Comparator.comparingInt(Result::rank));
        return out.size() > limit ? out.subList(0, limit) : out;
    }
}
