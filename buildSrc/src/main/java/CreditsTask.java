import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.inject.Inject;

import groovy.json.JsonSlurper;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Turns the tables of CREDITS-ASSETS.md and CREDITS.md into assets/credits/credits.tsv, read by the in-app credits
 * screen, at every build: the screen cannot drift from the files.
 *
 * Only sections with a directive comment are read:
 *   app: group=G [section=S] [dir=D] [changes=C] [license=L] [json=flags.json]   (in an HTML comment)
 * Every line of such a table must be understood, and every bundled photo, sound and font must be named by one of them,
 * otherwise the build stops with the list of the problems. Game images (drawable-nodpi) only give a warning.
 *
 * Columns: group, section, key (assets path without extension: localized label), title, author, license, license URL,
 * source URL, changes, file to look for (only for files that some builds leave out).
 */
@CacheableTask
public abstract class CreditsTask extends DefaultTask {
    @InputFiles @PathSensitive(PathSensitivity.NAME_ONLY) public abstract ConfigurableFileCollection getDocs();
    /** License texts to ship; GFDL-1.2.txt is only copied while an asset is under the GFDL. */
    @InputFiles @PathSensitive(PathSensitivity.NAME_ONLY) public abstract ConfigurableFileCollection getLicenseTexts();
    @InputDirectory @PathSensitive(PathSensitivity.RELATIVE) public abstract DirectoryProperty getMainDir();
    /** Maven groups that end up in the APK: each one must be named in the software table. */
    @Input public abstract SetProperty<String> getLibraryGroups();
    @OutputDirectory public abstract DirectoryProperty getOutputDir();

    @Inject protected abstract FileSystemOperations getFs();

    private static final Pattern DIRECTIVE = Pattern.compile("^<!--\\s*app:\\s*(.*?)\\s*-->");
    private static final Pattern LINK =
        Pattern.compile("\\[((?:[^\\[\\]]|\\[[^\\]]*\\])*)\\]\\((https?://(?:[^()\\s]|\\([^()\\s]*\\))+)\\)");
    private static final Pattern CODE = Pattern.compile("`([^`]+)`");
    private static final Pattern QUOTED = Pattern.compile("\u201C(.+?)\u201D");
    private static final Pattern CROPPED = Pattern.compile("\\s+\\(cropped(, resized)?\\)$");
    private static final Pattern CC = Pattern.compile("CC BY(-SA)? (\\d\\.\\d)");
    private static final Set<String> GROUPS = Set.of("animals", "flowers", "trees", "vehicles", "dinos", "flags", "sounds", "music",
        "sprites", "fonts", "words", "ai", "software");
    private static final Set<String> CHANGES = Set.of("none", "resized", "cropped", "audio", "layered", "reencoded", "mixed", "edited");
    private static final String KEEP_OUT = "Not redistributable";
    private static final String OURS = "repository licence";

    private final List<String> errors = new ArrayList<>();
    private final Set<String> bundled = new TreeSet<>();
    private final Set<String> credited = new TreeSet<>();
    private final Map<String, String[]> rows = new LinkedHashMap<>();
    private final Set<String> libraries = new TreeSet<>();

    @TaskAction
    public void run() throws IOException {
        errors.clear(); bundled.clear(); credited.clear(); rows.clear(); libraries.clear();
        Path main = getMainDir().get().getAsFile().toPath();
        list(main, "assets"); list(main, "res/raw"); list(main, "res/font"); list(main, "res/drawable-nodpi");

        for (File doc : getDocs()) parse(doc, main);

        for (String f : bundled) {
            if (credited.contains(f) || f.startsWith("assets/content/") || f.endsWith("/index.txt")) continue;
            if (f.startsWith("res/drawable")) getLogger().warn("Credits: no line covers {}", f);
            else errors.add(f + ": bundled in the app but named by no line of the credits");
        }
        for (String g : getLibraryGroups().get())
            if (libraries.stream().noneMatch(p -> g.equals(p) || p.endsWith(".*") && g.startsWith(p.substring(0, p.length() - 1))))
                errors.add("library " + g + ": in the APK but missing from the software table of CREDITS.md");
        if (!errors.isEmpty())
            throw new GradleException("Credits (" + errors.size() + " problem(s)):\n  " + String.join("\n  ", errors));

        Path out = getOutputDir().get().getAsFile().toPath().resolve("credits");
        getFs().delete(d -> d.delete(out));
        Files.createDirectories(out);
        Files.writeString(out.resolve("credits.tsv"), rows.values().stream()
            .map(r -> Arrays.stream(r).map(c -> c.replaceAll("\\s+", " ").trim()).collect(Collectors.joining("\t")))
            .collect(Collectors.joining("\n", "", "\n")), StandardCharsets.UTF_8);
        boolean gfdl = rows.values().stream().anyMatch(r -> r[5].startsWith("GFDL"));
        for (File t : getLicenseTexts())
            if (gfdl || !t.getName().startsWith("GFDL")) Files.copy(t.toPath(), out.resolve(t.getName().replace("LICENSE", "MIT.txt")));
        getLogger().info("Credits: {} entries", rows.size());
    }

    private void list(Path main, String sub) throws IOException {
        try (Stream<Path> s = Files.walk(main.resolve(sub))) {
            s.filter(Files::isRegularFile).forEach(p -> bundled.add(main.relativize(p).toString().replace('\\', '/')));
        }
    }

    // ------------------------------------------------------------------------------------------- Markdown
    private void parse(File doc, Path main) throws IOException {
        Map<String, String> dir = null;
        String[] header = null;
        String section = "";
        int n = 0, tableRows = 0;
        for (String line : Files.readAllLines(doc.toPath(), StandardCharsets.UTF_8)) {
            n++;
            String at = doc.getName() + ":" + n + ": ";
            if (line.startsWith("#")) {
                if (dir != null && tableRows == 0) errors.add(at + "no entry read in the section \"" + section + "\" above");
                dir = null; header = null; tableRows = 0; section = line;
                continue;
            }
            Matcher d = DIRECTIVE.matcher(line);
            if (d.find()) {
                dir = new HashMap<>();
                for (String kv : d.group(1).split("\\s+")) {
                    String[] p = kv.split("=", 2);
                    if (p.length != 2) errors.add(at + "bad directive \"" + kv + "\""); else dir.put(p[0], p[1]);
                }
                if (!GROUPS.contains(dir.getOrDefault("group", ""))) errors.add(at + "unknown group " + dir.get("group"));
                if (!CHANGES.contains(dir.getOrDefault("changes", "none"))) errors.add(at + "unknown changes " + dir.get("changes"));
                if (dir.containsKey("json")) tableRows += flags(main.resolve("assets/content/" + dir.get("json")), dir);
                continue;
            }
            if (!line.startsWith("|")) { header = null; continue; }
            String[] c = Arrays.stream(line.trim().replaceAll("^\\||\\|$", "").split("(?<!\\\\)\\|", -1))
                .map(x -> x.replace("\\|", "|").trim()).toArray(String[]::new);
            if (dir == null) { errors.add(at + "table without an \"app:\" directive under its heading"); dir = Map.of(); continue; }
            if (dir.isEmpty()) continue;
            if (header == null) { header = c; continue; }
            if (Arrays.stream(c).allMatch(x -> x.matches(":?-+:?"))) continue;
            tableRows++;
            if (c.length != header.length) { errors.add(at + c.length + " cells instead of " + header.length); continue; }
            try {
                row(header, c, dir);
            } catch (IllegalArgumentException e) {
                errors.add(at + e.getMessage());
            }
        }
        if (dir != null && tableRows == 0) errors.add(doc.getName() + ": no entry read in the section \"" + section + "\"");
    }

    private void row(String[] header, String[] c, Map<String, String> dir) {
        String group = dir.get("group");
        String author = "", license = dir.getOrDefault("license", ""), source, files = c[0];
        switch (header[0]) {
            case "Freesound":                        // Freesound | Author | Title | Used for
                Matcher id = LINK.matcher(c[0]);
                if (!id.matches()) throw new IllegalArgumentException("Freesound link expected: " + c[0]);
                author = c[1]; source = "[" + c[2] + "](" + id.group(2) + ")"; files = c[3];
                break;
            case "Pad":                              // Pad | Source | Note
                source = c[1];
                break;
            case "Local file": case "Package":       // Local file | Source | Author | License
                source = c[1]; author = c[2]; license = c[3];
                break;
            default: throw new IllegalArgumentException("unknown table, first column \"" + header[0] + "\"");
        }

        // "(cropped)" or "(cropped, resized)" after the source or the licence: this image was cropped too
        String changes = dir.getOrDefault("changes", "none");
        if (CROPPED.matcher(source).find() || CROPPED.matcher(license).find()) {
            changes = "cropped";
            source = CROPPED.matcher(source).replaceFirst(""); license = CROPPED.matcher(license).replaceFirst("");
        }

        List<String> names = new ArrayList<>();
        Matcher m = CODE.matcher(files);
        while (m.find()) names.add(m.group(1));
        if (names.isEmpty()) throw new IllegalArgumentException("no `file` in \"" + files + "\"");
        String first = null;
        for (String name : names) {
            if (group.equals("software")) { libraries.add(name); continue; }
            String pattern = resolve(name, header[0], dir.getOrDefault("dir", ""));
            if (first == null) first = pattern;
            Pattern p = glob(pattern);
            List<String> hit = bundled.stream().filter(f -> p.matcher(f).matches()).toList();
            if (hit.isEmpty() && !license.startsWith(KEEP_OUT)) throw new IllegalArgumentException("no such file: " + pattern);
            credited.addAll(hit);
        }

        if (author.equals("\u2014") && license.equals(OURS) || source.startsWith("Synthesized by ")) return;   // made for the app: nothing to credit

        String licenseUrl = "";
        Matcher l = LINK.matcher(license);
        if (l.matches()) { license = l.group(1); licenseUrl = l.group(2); }
        license = license.replaceAll("^CC0 1\\.0$", "CC0");
        Matcher cc = CC.matcher(license);
        if (licenseUrl.isEmpty()) {
            if (cc.matches()) licenseUrl = "https://creativecommons.org/licenses/by" + (cc.group(1) == null ? "" : "-sa") + "/" + cc.group(2) + "/";
            else if (license.equals("CC0")) licenseUrl = "https://creativecommons.org/publicdomain/zero/1.0/";
            else if (!license.equals("Public domain") && !license.equals("Copyrighted free use") && !license.equals(KEEP_OUT) && !(group.equals("ai") && license.startsWith("Model")))
                throw new IllegalArgumentException("unknown licence \"" + license + "\"");
        }
        if (!group.equals("ai") && license.matches(".*\\b(NC|ND)\\b.*")) throw new IllegalArgumentException("licence not allowed here: " + license);

        String key = "";
        if (first != null && first.startsWith("assets/") && !header[0].equals("Pad") && names.size() == 1 && !first.contains("*"))
            key = first.substring(7).replaceFirst("\\.[a-z]+$", "").replaceFirst("^(vehicle_sounds/.*)/\\d+$", "$1").replaceFirst("__\\d+$", "");
        List<String[]> works = works(source, author);
        for (String[] w : works) {
            if (license.startsWith(KEEP_OUT)) {
                for (String name : names) {
                    String f = resolve(name, header[0], dir.getOrDefault("dir", "")).substring(7);
                    add(group, dir.getOrDefault("section", ""), f.replaceFirst("\\.[a-z]+$", ""), w[0], w[1], license, licenseUrl, w[2], changes, f);
                }
            } else add(group, dir.getOrDefault("section", ""), key, w[0], w[1], license, licenseUrl, w[2], changes, "");
        }
    }

    /** The works named by a source cell: title, author, URL. */
    private static List<String[]> works(String source, String author) {
        List<String[]> out = new ArrayList<>();
        Matcher vcsl = Pattern.compile("Piano chord built from VCSL \u201C(.+?)\u201D samples.*").matcher(source);
        if (vcsl.matches()) {
            out.add(new String[] {vcsl.group(1) + " (VCSL)", "Versilian Studios", "https://github.com/sgossner/VCSL"});
            return out;
        }
        Matcher sonic = Pattern.compile("Sonic Pi sample `(.+?)` \\(from Freesound (\\[.+) by (.+)\\)").matcher(source);
        Matcher free = Pattern.compile("Freesound (\\[.+\\)) by (.+)").matcher(source);
        String title = null;
        if (sonic.matches()) { title = sonic.group(1) + " (Sonic Pi)"; source = sonic.group(2); author = sonic.group(3); }
        else if (free.matches()) {
            source = free.group(1); author = free.group(2);
            Matcher q = QUOTED.matcher(source);
            if (q.find()) title = q.group(1);
        }
        author = clean(author);
        if (author.isEmpty() || author.equals("\u2014")) throw new IllegalArgumentException("no author");
        Matcher m = LINK.matcher(source);
        while (m.find()) {
            String t = title != null ? title : m.group(1).replaceFirst("^File:", "");
            // a pack: the file used in it, or the instrument
            Matcher in = Pattern.compile("^ \\(`?([^`)]+)`?\\)").matcher(source.substring(m.end()));
            if (title == null && in.find()) t += " (" + in.group(1) + ")";
            else if (title == null && m.start() > 0 && out.isEmpty()) t += " (" + source.substring(0, m.start()).replaceAll("`|(\\s+(\u2014|from)\\s*$)", "").trim() + ")";
            out.add(new String[] {t, author, m.group(2)});
        }
        if (out.isEmpty()) throw new IllegalArgumentException("no source link in \"" + source + "\"");
        return out;
    }

    /** Commons "Artist" fields sometimes carry an address or a long notice after the name. */
    private static String clean(String author) {
        return author.replaceAll("(?i)( facebook)? the making of this document was supported by.*$", "")
            .replaceAll("\\s+\\S+ ?(\\[at\\]|@) ?\\S+\\.\\w+.*$", "").replaceAll("`|\\bUser:", "").replace("&amp;", "&").trim();
    }

    private void add(String... r) {
        // the same recording used by several sounds of one section is credited once
        String id = r[0] + "|" + r[1] + "|" + r[2] + "|" + r[9] + "|" + r[3] + "|" + r[7];
        rows.putIfAbsent(id, r);
    }

    private static String resolve(String name, String table, String dir) {
        if (table.equals("Freesound")) return "res/raw/sfx_" + name + "*.ogg";
        if (table.equals("Pad")) return "assets/" + dir + "/" + name + ".ogg";
        if (name.contains("/")) return "assets/" + name;
        if (dir.equals("raw") || dir.isEmpty() && name.endsWith(".ogg")) return "res/raw/" + name;
        if (dir.equals("font")) return "res/font/" + name;
        if (dir.equals("drawable") || dir.isEmpty() && name.endsWith(".webp")) return "res/drawable-nodpi/" + name;
        return "assets/" + dir + "/" + name;
    }

    /** "*" stays inside a folder, "**" does not; "1..3" is a range of numbers. */
    private static Pattern glob(String g) {
        String x = g.replaceAll("\\d+\\.\\.\\d+", "*");
        return Pattern.compile(Arrays.stream(x.split("(?<=\\*\\*)|(?=\\*\\*)")).map(p -> p.equals("**") ? ".*"
            : Arrays.stream(p.split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining("[^/]*"))).collect(Collectors.joining()));
    }

    private int flags(Path json, Map<String, String> dir) {
        int n = 0;
        for (Object o : (List<?>) new JsonSlurper().parse(json.toFile(), "UTF-8")) {
            Map<?, ?> f = (Map<?, ?>) o;
            String code = String.valueOf(f.get("code")), file = "assets/flags/" + code + ".webp";
            if (!bundled.contains(file)) errors.add(json.getFileName() + ": " + code + " has no image");
            credited.add(file);
            String url = String.valueOf(f.get("source")), license = String.valueOf(f.get("license")), author = clean(String.valueOf(f.get("artist")));
            if (!url.startsWith("https://") || license.isEmpty()) errors.add(json.getFileName() + ": " + code + " has no source or licence");
            if (author.matches("(?i)(null|see below\\.?|unknown.*|)")) author = "unknown";
            add(dir.get("group"), "", "flags/" + code, url.replaceFirst(".*/File:", "").replace('_', ' '), author, license, "", url, dir.getOrDefault("changes", "none"), "");
            n++;
        }
        return n;
    }
}
