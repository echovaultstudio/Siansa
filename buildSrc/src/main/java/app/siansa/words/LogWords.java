package app.siansa.words;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Lists the words Siansa's own code writes to its log, as the asset log-words.txt. A log that goes to the error tracker
 * keeps only these (log/LogCleaner.kt): any other word came from outside the code, such as a server's name or a song's.
 * Read from the text in every AppLog call, in every exception the code throws, and in the files that talk to servers.
 */
public abstract class LogWords extends DefaultTask {
    private static final Pattern CALL = Pattern.compile("\\bAppLog\\s*\\.\\s*[a-z]+\\s*\\(|\\b[A-Z]\\w*Exception\\s*\\(");
    /** The same split as LogCleaner's. */
    private static final Pattern SPLIT = Pattern.compile("[^\\p{L}\\p{N}._'’@%~$-]+");
    private static final Pattern TRIM = Pattern.compile("(?:^[.'’_%~$-]+)|(?:[.'’_%~$-]+$)");

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getSources();

    @OutputDirectory
    public abstract DirectoryProperty getOutputDir();

    @TaskAction
    public void write() throws IOException {
        SortedSet<String> words = new TreeSet<>();
        for (File file : getSources().getAsFileTree().getFiles()) {
            if (!file.getName().endsWith(".kt")) continue;
            String code = Files.readString(file.toPath());
            String path = file.getPath().replace(File.separatorChar, '/');
            if (path.contains("/siansa/net/") || path.contains("/siansa/log/")) {
                read(code, 0, code.length(), words);
            } else {
                Matcher call = CALL.matcher(code);
                while (call.find()) read(code, call.end() - 1, -1, words);
            }
        }
        File dir = getOutputDir().get().getAsFile();
        Files.createDirectories(dir.toPath());
        Files.write(new File(dir, "log-words.txt").toPath(), words, StandardCharsets.UTF_8);
    }

    /** Takes the text between quotes from [at], to [end], or to the bracket that closes the one at [at] when it is -1. */
    private static void read(String code, int at, int end, SortedSet<String> words) {
        int depth = 0;
        int i = at;
        while (i < (end < 0 ? code.length() : end)) {
            char c = code.charAt(i);
            if (code.startsWith("//", i)) {
                int line = code.indexOf('\n', i);
                i = line < 0 ? code.length() : line;
            } else if (code.startsWith("/*", i)) {
                int close = code.indexOf("*/", i);
                i = close < 0 ? code.length() : close + 2;
            } else if (c == '\'') {
                i += code.startsWith("\\u", i + 1) ? 8 : code.startsWith("\\", i + 1) ? 4 : 3;
            } else if (c == '"') {
                i = text(code, i, words);
            } else {
                if (c == '(' || c == '{') depth++;
                if ((c == ')' || c == '}') && --depth == 0 && end < 0) return;
                i++;
            }
        }
    }

    /** Reads one piece of text whose first quote is at [at], what is worked out inside it too; returns where it is over. */
    private static int text(String code, int at, SortedSet<String> words) {
        String quote = code.startsWith("\"\"\"", at) ? "\"\"\"" : "\"";
        StringBuilder said = new StringBuilder();
        int i = at + quote.length();
        while (i < code.length() && !code.startsWith(quote, i)) {
            char c = code.charAt(i);
            if (c == '\\' && quote.length() == 1) {
                said.append(' ');
                i += code.startsWith("\\u", i) ? 6 : 2;
            } else if (code.startsWith("${", i)) {
                int depth = 0;
                int from = ++i;
                do {
                    if (code.charAt(i) == '"') {
                        i = text(code, i, words);
                        continue;
                    }
                    if (code.charAt(i) == '{') depth++;
                    if (code.charAt(i) == '}') depth--;
                    i++;
                } while (depth > 0 && i < code.length());
                if (i > from) said.append(' ');
            } else if (c == '$' && i + 1 < code.length() && Character.isJavaIdentifierStart(code.charAt(i + 1))) {
                i++;
                while (i < code.length() && Character.isJavaIdentifierPart(code.charAt(i))) i++;
                said.append(' ');
            } else {
                said.append(c);
                i++;
            }
        }
        for (String word : split(said.toString())) words.add(word);
        return i + quote.length();
    }

    private static List<String> split(String text) {
        List<String> words = new ArrayList<>();
        for (String part : SPLIT.split(text)) {
            String word = TRIM.matcher(part).replaceAll("");
            if (!word.isEmpty()) words.add(word);
        }
        return words;
    }
}
