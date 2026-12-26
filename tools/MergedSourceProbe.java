import dalvik.system.DexClassLoader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Minimal ART loading check, with official host stubs; not an App playback test. */
public final class MergedSourceProbe {
    public static void main(String[] args) throws Exception {
        DexClassLoader loader = new DexClassLoader(args[0], args[1], null,
                MergedSourceProbe.class.getClassLoader());
        Class<?> entry = loader.loadClass("com.github.eprendre.sources_by_m1ngzer.SourceEntry");
        List<?> sources = (List<?>) entry.getMethod("getSources").invoke(null);
        if (sources.size() != 4) throw new AssertionError("Expected 4 sources: " + sources.size());
        Set<String> ids = new HashSet<>();
        for (Object source : sources) {
            String id = (String) source.getClass().getMethod("getSourceId").invoke(source);
            String name = (String) source.getClass().getMethod("getName").invoke(source);
            if (!ids.add(id)) throw new AssertionError("Duplicate source ID: " + id);
            System.out.println("SOURCE_OK " + name + " " + id);
        }
        Set<String> expected = new HashSet<>(Arrays.asList(
                "5a642d2d47244ad9b5f6c5c1e801b3c8",
                "e898c34fe8fa4956923b362f0b8dd4dd",
                "3b8d1f4a6c2e4f0d9b7a5e1c8d3f2a60",
                "4f7b457d28ef4128939190ef37a3b593"));
        if (!ids.equals(expected)) throw new AssertionError("Original source IDs changed: " + ids);
        System.out.println("MERGED_SOURCE_OK count=4 original_ids_preserved=true");
    }
}
