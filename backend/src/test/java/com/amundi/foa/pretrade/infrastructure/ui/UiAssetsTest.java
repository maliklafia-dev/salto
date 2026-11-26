package com.amundi.foa.pretrade.infrastructure.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Guards Angular sources and their packaged assets: local resources, safe templates, imports and accessibility.
 */
class UiAssetsTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().getFileName().toString().equals("backend")
            ? Path.of("..").toAbsolutePath().normalize() : Path.of("").toAbsolutePath();
    private static final Path SOURCE = ROOT.resolve("frontend/src");
    private static final Path BUILT = ROOT.resolve("frontend/dist/browser");
    private static final Path INDEX = BUILT.resolve("index.html");
    private static final List<String> VIEWS = List.of("portfolio", "market", "cockpit", "simulator", "comparator", "mandate", "journal", "settings");
    private static final Pattern REFERENCE = Pattern.compile("(?:href|src)=\"([^\"]+)\"");
    private static final Pattern CSS_URL = Pattern.compile("url\\(\\s*['\"]?([^)'\"\\s]+)");
    private static final Pattern IMPORT = Pattern.compile("(?:(?:import|export)\\s[^;]*?from\\s*|import\\s*\\(\\s*|import\\s+)[\"'](\\.{1,2}/[^\"']+)[\"']");
    private static final Pattern MARKUP_INJECTION = Pattern.compile(
            "innerHTML|outerHTML|insertAdjacentHTML|document\\.write|bypassSecurityTrust|\\beval\\s*\\(|new\\s+Function\\s*\\(|setAttribute\\(\\s*[\"']style[\"']|javascript:");

    @Test
    void the_page_reaches_the_eight_views_and_every_built_asset_it_references_is_local() {
        String html = read(INDEX);
        String routes = read(SOURCE.resolve("app/app.routes.ts"));
        VIEWS.forEach(view -> assertThat(routes).as("navigation to " + view)
                .containsPattern("path\\s*:\\s*['\"]" + view + "['\"]"));
        Matcher references = REFERENCE.matcher(html);
        int checked = 0;
        while (references.find()) {
            String target = references.group(1);
            if (target.startsWith("#") || target.equals("/")) {
                continue;
            }
            assertThat(target).as("external reference " + target).doesNotStartWith("http:").doesNotStartWith("https:").doesNotStartWith("//");
            assertThat(BUILT.resolve(target.replaceFirst("^/", ""))).as("built asset " + target).isRegularFile();
            checked++;
        }
        assertThat(checked).isGreaterThanOrEqualTo(2);
        assertThat(html).containsPattern("<script[^>]+src=").containsPattern("<link[^>]+rel=\"stylesheet\"");
    }

    @Test
    void stylesheets_only_load_local_fonts_and_images_that_exist() {
        List<Path> stylesheets = files(BUILT, ".css");
        assertThat(stylesheets).isNotEmpty();
        for (Path stylesheet : stylesheets) {
            Matcher urls = CSS_URL.matcher(read(stylesheet));
            while (urls.find()) {
                String target = urls.group(1);
                assertThat(target).doesNotStartWith("http").doesNotStartWith("//");
                if (!target.startsWith("data:")) {
                    Path asset = target.startsWith("/") ? BUILT.resolve(target.substring(1)) : stylesheet.getParent().resolve(target).normalize();
                    assertThat(asset).as(stylesheet + " -> " + target).isRegularFile();
                }
            }
        }
    }

    @Test
    void no_source_injects_text_as_markup_or_runs_text_as_code() {
        List<String> offenders = new ArrayList<>();
        List<Path> sources = new ArrayList<>(files(SOURCE, ".ts"));
        sources.addAll(files(SOURCE, ".html"));
        for (Path script : sources) {
            if (MARKUP_INJECTION.matcher(read(script)).find()) {
                offenders.add(SOURCE.relativize(script).toString());
            }
        }
        String html = read(INDEX);
        assertThat(offenders).isEmpty();
        assertThat(html).doesNotContainPattern("\\son[a-z]+=").doesNotContain(" style=").doesNotContainPattern("<script(?![^>]*\\ssrc=)");
        for (Path template : files(SOURCE, ".html")) {
            assertThat(read(template)).as("safe template " + template)
                    .doesNotContainPattern("\\son[a-z]+=").doesNotContain(" style=").doesNotContainPattern("<script\\b");
        }
    }

    @Test
    void every_imported_module_exists_and_none_is_orphaned() {
        Path entry = SOURCE.resolve("main.ts");
        assertThat(entry).isRegularFile();
        Set<Path> reached = new HashSet<>();
        List<Path> queue = new ArrayList<>(List.of(entry));
        while (!queue.isEmpty()) {
            Path module = queue.remove(0);
            if (!reached.add(module)) {
                continue;
            }
            Matcher imports = IMPORT.matcher(read(module));
            while (imports.find()) {
                Path imported = module.getParent().resolve(imports.group(1)).normalize();
                Path target = resolveModule(imported);
                assertThat(target).as(module + " imports " + imports.group(1)).isRegularFile();
                queue.add(target);
            }
        }
        Set<Path> all = new HashSet<>(files(SOURCE, ".ts"));
        assertThat(all).as("modules never imported").isSubsetOf(reached);
    }

    @Test
    void the_page_declares_language_skip_link_landmarks_and_accessible_names() {
        assertThat(read(SOURCE.resolve("index.html"))).containsPattern("<html[^>]*\\slang=\"(fr|en)\"");
        String html = files(SOURCE, ".html").stream().map(UiAssetsTest::read).reduce("", (left, right) -> left + "\n" + right);
        assertThat(html).containsPattern("class=\"skip-link\"[^>]*href=\"#main\"|href=\"#main\"[^>]*class=\"skip-link\"");
        assertThat(html).contains("<header").contains("<nav").containsPattern("<main[^>]*\\sid=\"main\"").contains("<aside");
        Matcher buttons = Pattern.compile("<button([^>]*)>(.*?)</button>", Pattern.DOTALL).matcher(html);
        while (buttons.find()) {
            String visibleText = buttons.group(2).replaceAll("<[^>]+>", "").strip();
            assertThat(visibleText.isEmpty() ? buttons.group(1) : "aria-label").as("button without a name: " + buttons.group()).contains("aria-label");
        }
        Matcher controls = Pattern.compile("<(?:input|select|textarea)([^>]*)>").matcher(html);
        while (controls.find()) {
            String attributes = controls.group(1);
            Matcher id = Pattern.compile("\\sid=\"([^\"]+)\"").matcher(attributes);
            Matcher boundId = Pattern.compile("\\[id\\]=\"([^\"]+)\"").matcher(attributes);
            boolean labelled = attributes.contains("aria-label") || (id.find() && html.contains("for=\"" + id.group(1) + "\""))
                    || (boundId.find() && html.contains("[for]=\"" + boundId.group(1) + "\""));
            assertThat(labelled).as("unlabelled control: " + controls.group()).isTrue();
        }
    }

    private static Path resolveModule(Path imported) {
        if (Files.isRegularFile(imported)) return imported;
        Path typescript = Path.of(imported.toString().replaceFirst("\\.js$", "") + ".ts");
        if (Files.isRegularFile(typescript)) return typescript;
        Path index = imported.resolve("index.ts");
        return Files.isRegularFile(index) ? index : typescript;
    }

    private static List<Path> files(Path folder, String extension) {
        assertThat(folder).as("Angular source/build directory; build the frontend before packaged verification").isDirectory();
        try (Stream<Path> walk = Files.walk(folder)) {
            return walk.filter(path -> path.toString().endsWith(extension))
                    .filter(path -> !path.toString().endsWith(".spec.ts") && !path.toString().endsWith(".d.ts")).toList();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String read(Path path) {
        assertThat(path).as("required Angular source or compiled asset").isRegularFile();
        try {
            return Files.readString(path);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
