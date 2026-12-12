import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

/** args: outFile, then groups "file=currentPath:old1,old2,..." */
public class GenHistory {
    public static void main(String[] args) throws Exception {
        Yaml yaml = new Yaml();
        Map<String, Object> out = new LinkedHashMap<>();
        for (int a = 1; a < args.length; a++) {
            String[] fileAndRest = args[a].split("=", 2);
            String[] paths = fileAndRest[1].split(";");
            Map<String, Object> current = flat(yaml.load(Files.readString(Path.of(paths[0]))));
            Map<String, Set<Object>> old = new LinkedHashMap<>();
            for (int i = 1; i < paths.length; i++) {
                Map<String, Object> o = flat(yaml.load(Files.readString(Path.of(paths[i]))));
                for (Map.Entry<String, Object> e : o.entrySet()) {
                    Object now = current.get(e.getKey());
                    if (now == null || norm(now).equals(norm(e.getValue()))) {
                        continue;
                    }
                    old.computeIfAbsent(e.getKey(), k -> new LinkedHashSet<>()).add(e.getValue());
                }
            }
            if (!old.isEmpty()) {
                Map<String, Object> entries = new LinkedHashMap<>();
                old.forEach((k, v) -> entries.put(k, new ArrayList<>(v)));
                out.put(fileAndRest[0], entries);
            }
        }
        DumperOptions opts = new DumperOptions();
        opts.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        opts.setDefaultScalarStyle(DumperOptions.ScalarStyle.DOUBLE_QUOTED);
        opts.setWidth(4000);
        opts.setAllowUnicode(true);
        String header = "# Earlier bundled default values, per file and key (generated from the project history).\n"
                + "# When a server's file still holds one of these exact values the line was never customised, so the\n"
                + "# current default is used instead. Customised lines are always kept.\n";
        Files.writeString(Path.of(args[0]), header + new Yaml(opts).dump(out));
    }

    static String norm(Object o) {
        return o instanceof List<?> l ? String.join("\n", l.stream().map(String::valueOf).toList()) : String.valueOf(o);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> flat(Object root) {
        Map<String, Object> out = new LinkedHashMap<>();
        walk("", (Map<?, ?>) root, out);
        return out;
    }

    @SuppressWarnings("unchecked")
    static void walk(String prefix, Map<?, ?> map, Map<String, Object> out) {
        for (Map.Entry<?, ?> e : map.entrySet()) {
            String key = prefix.isEmpty() ? String.valueOf(e.getKey()) : prefix + "." + e.getKey();
            if (e.getValue() instanceof Map<?, ?> m) {
                walk(key, m, out);
            } else if (e.getValue() != null) {
                out.put(key, e.getValue());
            }
        }
    }
}
