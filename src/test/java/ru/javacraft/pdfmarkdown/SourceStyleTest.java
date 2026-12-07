package ru.javacraft.pdfmarkdown;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePathScanner;
import org.junit.jupiter.api.Test;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет требования к исходникам через AST JDK без стороннего парсера. */
class SourceStyleTest {
    /** Проверяет длину методов, Javadoc и запрет var в основном коде модуля. */
    @Test void enforcesDocumentedShortMethodsAndExplicitProductionTypes() throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).as("Run tests on JDK 17 or later").isNotNull();
        List<String> violations = new ArrayList<>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            JavacTask task = (JavacTask) compiler.getTask(null, files, null, List.of("-proc:none", "--release", "17"),
                    null, files.getJavaFileObjectsFromPaths(sources()));
            DocTrees trees = DocTrees.instance(task);
            for (CompilationUnitTree unit : task.parse()) new StyleScanner(unit, trees, violations).scan(unit, null);
        }
        assertThat(violations).as("Source style violations").isEmpty();
    }

    /** Собирает основной и тестовый Java-код, исключая результаты сборки. */
    private List<Path> sources() throws Exception {
        try (var paths = Files.walk(Path.of("src"))) {
            return paths.filter(path -> path.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static final class StyleScanner extends TreePathScanner<Void, Void> {
        private final CompilationUnitTree unit;
        private final DocTrees trees;
        private final List<String> violations;
        private final String source;
        private final boolean production;

        /** Привязывает проверку к исходному тексту и таблице позиций одного файла. */
        private StyleScanner(CompilationUnitTree unit, DocTrees trees, List<String> violations) throws Exception {
            this.unit = unit;
            this.trees = trees;
            this.violations = violations;
            source = unit.getSourceFile().getCharContent(true).toString();
            production = unit.getSourceFile().toUri().getPath().contains("/src/main/");
        }

        /** Проверяет реальные объявления методов и конструкторов, включая тестовые. */
        @Override public Void visitMethod(MethodTree method, Void unused) {
            long start = trees.getSourcePositions().getStartPosition(unit, method);
            long end = trees.getSourcePositions().getEndPosition(unit, method);
            long lines = unit.getLineMap().getLineNumber(end - 1) - unit.getLineMap().getLineNumber(start) + 1;
            if (lines > 20) report(method.getName() + " has " + lines + " lines (maximum 20)");
            if (trees.getDocCommentTree(getCurrentPath()) == null) report(method.getName() + " has no Javadoc");
            return super.visitMethod(method, unused);
        }

        /** Находит var в объявлениях переменных основного кода, не затрагивая лямбды. */
        @Override public Void visitVariable(VariableTree variable, Void unused) {
            long start = trees.getSourcePositions().getStartPosition(unit, variable);
            long end = trees.getSourcePositions().getEndPosition(unit, variable);
            if (production && start >= 0 && end >= start) {
                String declaration = source.substring((int) start, (int) end).stripLeading();
                if (declaration.matches("(?s)(?:final\\s+)?var\\s+.*")) report("var declaration: " + variable.getName());
            }
            return super.visitVariable(variable, unused);
        }

        /** Добавляет диагностику с именем файла для удобного исправления в сборке. */
        private void report(String message) { violations.add(unit.getSourceFile().getName() + ": " + message); }
    }
}
