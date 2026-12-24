package so.alaz.glintwork.ce;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The Glintwork id of a kit of CrazyEnchantments, from the name {@code GKitz.yml} gives it. */
public final class CeKitIds {

    /** The most characters of a kit id. */
    public static final int LONGEST = 64;

    private static final String PREFIX = "kit_";

    private CeKitIds() {
    }

    /**
     * The id of the kit named {@code name}: the name in lower case, each character other than {@code a} to
     * {@code z}, {@code 0} to {@code 9} and {@code _} as {@code _}, with {@code kit_} in front when it does not
     * start with a letter, cut at {@link #LONGEST} characters. {@code PeaceKeeper} is {@code peacekeeper}.
     */
    public static String id(String name) {
        StringBuilder id = new StringBuilder();
        name.toLowerCase(Locale.ROOT).codePoints().forEach(character -> id.append(
            character >= 'a' && character <= 'z' || character >= '0' && character <= '9' || character == '_'
                ? (char) character : '_'));
        if (id.isEmpty() || id.charAt(0) < 'a' || id.charAt(0) > 'z') {
            id.insert(0, PREFIX);
        }
        return id.length() > LONGEST ? id.substring(0, LONGEST) : id.toString();
    }

    /**
     * The id of each of {@code names}, by name in the order given: {@link #id}, and for a name whose id an earlier
     * name has, that id with {@code _2}, {@code _3} and so on, the first number no name has, so that no two names
     * share an id. A numbered id is cut before its number to stay within {@link #LONGEST} characters. A name given
     * twice keeps its first id.
     */
    public static Map<String, String> assign(List<String> names) {
        Map<String, String> ids = new LinkedHashMap<>();
        Set<String> taken = new HashSet<>();
        for (String name : names) {
            if (ids.containsKey(name)) {
                continue;
            }
            String base = id(name);
            String id = base;
            for (int number = 2; taken.contains(id); number++) {
                String suffix = "_" + number;
                id = base.substring(0, Math.min(base.length(), LONGEST - suffix.length())) + suffix;
            }
            taken.add(id);
            ids.put(name, id);
        }
        return ids;
    }
}
