package io.github.muratkeremozcan.playwrightutils.burnin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.muratkeremozcan.playwrightutils.internal.Logger;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BurnInAnalyzerTest {

  private static final String WARNING = "warning";
  private static final String MODULE = "api";
  private static final String MAIN = "api/src/main/java";
  private static final String TEST = "api/src/test/java";

  @TempDir Path folder;

  private final List<String> warnings = new CopyOnWriteArrayList<>();

  @BeforeEach
  void recordWarnings() {
    Loggers.register(
        (Logger)
            Proxy.newProxyInstance(
                Logger.class.getClassLoader(),
                new Class<?>[] {Logger.class},
                (proxy, method, arguments) -> {
                  if (WARNING.equals(method.getName())) {
                    warnings.add((String) arguments[0]);
                  }
                  return null;
                }));
  }

  @AfterEach
  void restoreLogger() {
    Loggers.reset();
  }

  // --- Changed files ---

  @Test
  void collectsCommittedStagedUnstagedAndUntrackedChanges() {
    var project =
        FixtureProject.create(folder)
            .write("committed.txt", "1")
            .write("staged.txt", "1")
            .write("unstaged.txt", "1")
            .write("same.txt", "1")
            .commitAndBranch()
            .write("committed.txt", "2")
            .commit()
            .write("staged.txt", "2");
    project.git("add", "staged.txt");
    project.write("unstaged.txt", "2").write("untracked.txt", "1").write("build/ignored.txt", "1");

    assertThat(analyze(project).changedFiles())
        .containsExactly("committed.txt", "staged.txt", "unstaged.txt", "untracked.txt");
  }

  @Test
  void seesStagedChangesThatTheWorkingTreeReverted() {
    var project = FixtureProject.create(folder).write("a.txt", "1").commitAndBranch();
    project.write("a.txt", "2").git("add", "a.txt");
    project.write("a.txt", "1");

    assertThat(analyze(project).changedFiles()).containsExactly("a.txt");
  }

  @Test
  void leavesOutWhatTheBaseBranchGainedMeanwhile() {
    var project = FixtureProject.create(folder).commitAndBranch().write("mine.txt", "1").commit();
    project.git("checkout", "--quiet", "main");
    project.write("theirs.txt", "1").commit();
    project.git("checkout", "--quiet", "change");

    assertThat(analyze(project).changedFiles()).containsExactly("mine.txt");
  }

  @Test
  void keepsUnusualFileNamesVerbatim() {
    var name = "a b;$(echo x)\"q\" é.txt";
    var project = FixtureProject.create(folder).commitAndBranch().write(name, "1");

    assertThat(analyze(project).changedFiles()).containsExactly(name);
  }

  @Test
  void ignoresRepositoryVariablesThatHooksExport() throws IOException {
    var other = FixtureProject.create(Files.createDirectory(folder.resolve("other"))).commit();
    var project =
        FixtureProject.create(Files.createDirectory(folder.resolve("project")))
            .commitAndBranch()
            .write("a.txt", "1");
    var environment = new HashMap<>(System.getenv());
    environment.put("GIT_DIR", other.root().resolve(".git").toString());
    environment.put("GIT_WORK_TREE", other.root().toString());
    environment.put("GIT_INDEX_FILE", other.root().resolve(".git/index").toString());

    var selection = new BurnInAnalyzer(project.options(MODULE).build(), environment).analyze();

    assertThat(selection.changedFiles()).containsExactly("a.txt");
  }

  @Test
  void namesTheMissingBaseBranch() {
    var project = FixtureProject.create(folder).commit();
    var analyzer = new BurnInAnalyzer(project.options(MODULE).baseBranch("no-such").build());

    assertThatExceptionOfType(BurnInException.class)
        .isThrownBy(analyzer::analyze)
        .withMessageContaining("'no-such'")
        .withMessageContaining("does not exist");
  }

  @Test
  void acceptsOneCommitAsBaseAndNoRange() {
    var project = FixtureProject.create(folder).commitAndBranch().write("a.txt", "1").commit();
    var commit = project.git("rev-parse", "main");
    var range = new BurnInAnalyzer(project.options(MODULE).baseBranch("main..change").build());

    assertThat(analyze(project.options(MODULE).baseBranch(commit)).changedFiles())
        .containsExactly("a.txt");
    assertThatExceptionOfType(BurnInException.class)
        .isThrownBy(range::analyze)
        .withMessageContaining("main..change");
  }

  @Test
  void reportsFoldersOutsideGitAndMissingFolders() {
    var environment = Map.of("PATH", System.getenv("PATH"), "GIT_CEILING_DIRECTORIES", "/");
    var outside = BurnInOptions.builder().projectRoot(folder).module(module()).build();
    var missing =
        BurnInOptions.builder().projectRoot(folder.resolve("gone")).module(module()).build();

    assertThatExceptionOfType(BurnInException.class)
        .isThrownBy(() -> new BurnInAnalyzer(outside, environment).analyze())
        .withMessageContaining("not a git repository");
    assertThatExceptionOfType(BurnInException.class)
        .isThrownBy(() -> new BurnInAnalyzer(missing).analyze())
        .withMessageContaining("gone");
  }

  // --- Selection ---

  @Test
  void selectsExactlyTheTestsThatUseTheChangedHelper() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Helper", "static int id() { return 1; }")
            .javaClass(TEST, "OneTest", "int id = Helper.id();")
            .javaClass(TEST, "TwoTest", "Helper helper;")
            .javaClass(TEST, "ThreeTest", "")
            .javaClass(TEST, "FourTest", "ThreeTest other;")
            .javaClass(TEST, "FiveTest", "String name = \"Helper\";")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Helper.java", "// changed\n");

    var selection = analyze(project);

    assertThat(selection.tests())
        .containsExactly(
            new AffectedTest(":api", "app.OneTest"), new AffectedTest(":api", "app.TwoTest"));
    assertThat(selection.dependenciesRead()).isTrue();
    assertThat(warnings).isEmpty();
  }

  @Test
  void followsHelpersOfHelpersFromMainCode() {
    var project =
        FixtureProject.create(folder)
            .javaClass(MAIN, "Deep", "")
            .javaClass(MAIN, "Middle", "Deep deep;")
            .javaClass(TEST, "Near", "Middle middle;")
            .javaClass(TEST, "MovieTest", "Near near;")
            .javaClass(TEST, "OtherTest", "")
            .compile(MODULE)
            .commitAndBranch()
            .append(MAIN + "/app/Deep.java", "// changed\n");

    assertThat(classNames(analyze(project))).containsExactly("app.MovieTest");
  }

  @Test
  void selectsEditedAndNewTests() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "EditedTest", "")
            .javaClass(TEST, "OtherTest", "")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/EditedTest.java", "// changed\n")
            .javaClass(TEST, "NewTest", "");

    assertThat(classNames(analyze(project))).containsExactly("app.EditedTest", "app.NewTest");
  }

  @Test
  void seesDependenciesInAnnotationsGenericsAndStrings() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Used", "static Object[] values() { return new Object[0]; }")
            .write(TEST + "/app/Uses.java", "package app; @interface Uses { Class<?> value(); }")
            .write(
                TEST + "/app/AnnotatedTest.java",
                "package app; @Uses(Used.class) class AnnotatedTest {}")
            .javaClass(TEST, "GenericTest", "java.util.List<java.util.Set<Used>> all;")
            .javaClass(TEST, "ArrayTest", "Object all = new Used[0][0];")
            .javaClass(TEST, "NamedTest", "String source = \"app.Used#values\";")
            .javaClass(TEST, "OtherTest", "")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Used.java", "// changed\n");

    assertThat(classNames(analyze(project)))
        .containsExactly("app.AnnotatedTest", "app.ArrayTest", "app.GenericTest", "app.NamedTest");
  }

  @Test
  void followsConstantsThatTheCompilerCopiesWithoutReference() {
    var project =
        FixtureProject.create(folder)
            .javaClass(MAIN, "Paths", "public static final String MOVIES = \"/movies\";")
            .write(MAIN + "/app/More.java", "package app; public class More extends Paths {}")
            .write(MAIN + "/app/At.java", "package app; public @interface At { String value(); }")
            .write(
                TEST + "/other/ImportTest.java",
                "package other; import static app.Paths.*; @app.At(MOVIES) class ImportTest {}")
            .javaClass(TEST, "InheritedTest", "@At(More.MOVIES) void test() {}")
            .javaClass(
                TEST,
                "LabelTest",
                "boolean f(String s) { switch (s) { case Paths.MOVIES: return true;"
                    + " default: return false; } }")
            .write(
                TEST + "/other/UnrelatedTest.java",
                "package other; class UnrelatedTest { java.nio.file.Paths paths; }")
            .compile(MODULE)
            .commitAndBranch()
            .append(MAIN + "/app/Paths.java", "// changed\n");

    assertThat(classNames(analyze(project)))
        .containsExactly("app.InheritedTest", "app.LabelTest", "other.ImportTest");
  }

  @Test
  void tellsClassesWithTheSameSimpleNameApart() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Helper", "")
            .write(TEST + "/other/Helper.java", "package other; class Helper {}")
            .write(TEST + "/other/OtherTest.java", "package other; class OtherTest { Helper h; }")
            .javaClass(TEST, "MovieTest", "Helper helper;")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Helper.java", "// changed\n");

    assertThat(classNames(analyze(project))).containsExactly("app.MovieTest");
  }

  @Test
  void treatsTheClassesOfOneFileAsOne() {
    var project =
        FixtureProject.create(folder)
            .write(
                TEST + "/app/Outer.java",
                "package app; class Outer { static class Inner {} } class Neighbor {}")
            .javaClass(TEST, "InnerTest", "Object inner = new Outer.Inner();")
            .javaClass(TEST, "OuterTest", "Object outer = new Outer();")
            .javaClass(TEST, "NeighborTest", "Object neighbor = new Neighbor();")
            .javaClass(TEST, "NestedTest", "class Cases { Outer.Inner inner; }")
            .javaClass(TEST, "OtherTest", "")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Outer.java", "// changed\n");

    assertThat(classNames(analyze(project)))
        .containsExactly("app.InnerTest", "app.NeighborTest", "app.NestedTest", "app.OuterTest");
  }

  @Test
  void followsClassesWithoutDebugInformation() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Outer", "static class Inner {}")
            .javaClass(TEST, "MovieTest", "class Cases { Outer.Inner inner; }")
            .compile(List.of("-g:none"), MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Outer.java", "// changed\n");

    assertThat(classNames(analyze(project))).containsExactly("app.MovieTest");
  }

  @Test
  void selectsSubclassesOfAnAbstractTestWithoutTheTestItself() {
    var project =
        FixtureProject.create(folder)
            .write(TEST + "/app/BaseTest.java", "package app; abstract class BaseTest {}")
            .write(TEST + "/app/MovieTest.java", "package app; class MovieTest extends BaseTest {}")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/BaseTest.java", "// changed\n");

    assertThat(classNames(analyze(project))).containsExactly("app.MovieTest");
  }

  @Test
  void ignoresMainClassesNamedLikeTests() {
    var project =
        FixtureProject.create(folder)
            .javaClass(MAIN, "LoadTest", "")
            .javaClass(TEST, "MovieTest", "LoadTest load;")
            .compile(MODULE)
            .commitAndBranch()
            .append(MAIN + "/app/LoadTest.java", "// changed\n");

    assertThat(classNames(analyze(project))).containsExactly("app.MovieTest");
  }

  @Test
  void findsTestsThroughCustomPatterns() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "MovieSpec", "")
            .javaClass(TEST, "MovieTest", "")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/MovieSpec.java", "// changed\n")
            .append(TEST + "/app/MovieTest.java", "// changed\n");

    var selection = analyze(project.options(MODULE).testPatterns(List.of("**/*Spec.java")));

    assertThat(classNames(selection)).containsExactly("app.MovieSpec");
  }

  @Test
  void followsClassesAcrossModulesAndGroupsTestsByModule() {
    var project =
        FixtureProject.create(folder)
            .javaClass("lib/src/main/java", "Client", "")
            .javaClass("lib/src/test/java", "ClientTest", "Client client;")
            .javaClass("e2e/src/test/java", "MovieTest", "Client client;")
            .javaClass("e2e/src/test/java", "OtherTest", "")
            .compile("lib")
            .compile("e2e", "lib")
            .commitAndBranch()
            .append("lib/src/main/java/app/Client.java", "// changed\n");

    var selection = analyze(project.options("lib", "e2e", "empty"));

    assertThat(selection.classNamesByModule())
        .isEqualTo(Map.of(":lib", List.of("app.ClientTest"), ":e2e", List.of("app.MovieTest")));
    assertThat(warnings).isEmpty();
  }

  @Test
  void prefersClassesOfTheSameModuleOverNamesakes() {
    var project =
        FixtureProject.create(folder)
            .javaClass("one/src/test/java", "Helper", "")
            .javaClass("one/src/test/java", "OneTest", "Helper helper;")
            .javaClass("two/src/test/java", "Helper", "")
            .javaClass("two/src/test/java", "TwoTest", "Helper helper;")
            .compile("one")
            .compile("two")
            .commitAndBranch()
            .append("one/src/test/java/app/Helper.java", "// changed\n");

    assertThat(analyze(project.options("one", "two")).tests())
        .containsExactly(new AffectedTest(":one", "app.OneTest"));
  }

  @Test
  void worksWhenTheProjectIsInsideTheRepository() {
    var project =
        FixtureProject.create(folder, "java/project")
            .javaClass(TEST, "Helper", "")
            .javaClass(TEST, "MovieTest", "Helper helper;")
            .write("../../root.txt", "1")
            .write("../sibling/b.txt", "1")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Helper.java", "// changed\n")
            .append("../../root.txt", "2")
            .append("../sibling/b.txt", "2")
            .write("../../new.txt", "1");

    var selection = analyze(project);

    assertThat(selection.changedFiles())
        .containsExactly(
            "../../new.txt", "../../root.txt", "../sibling/b.txt", TEST + "/app/Helper.java");
    assertThat(classNames(selection)).containsExactly("app.MovieTest");
  }

  // --- Deleted, renamed and resource files ---

  @Test
  void selectsTestsWhoseClassesStillReferToDeletedHelpers() throws IOException {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Helper", "")
            .javaClass(TEST, "MovieTest", "Helper helper;")
            .javaClass(TEST, "OtherTest", "")
            .compile(MODULE)
            .commitAndBranch()
            .delete(TEST + "/app/Helper.java");
    Files.delete(project.classFolder(MODULE, "test").resolve("app/Helper.class"));

    assertThat(classNames(analyze(project))).containsExactly("app.MovieTest");
  }

  @Test
  void neverSelectsDeletedTests() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "GoneTest", "")
            .javaClass(TEST, "OtherTest", "")
            .compile(MODULE)
            .commitAndBranch()
            .delete(TEST + "/app/GoneTest.java");

    assertThat(analyze(project).tests()).isEmpty();
  }

  @Test
  void treatsRenamesAsDeletedAndNewFiles() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "OldHelper", "")
            .javaClass(TEST, "OldTest", "OldHelper helper;")
            .javaClass(TEST, "OtherTest", "")
            .commitAndBranch()
            .delete(TEST + "/app/OldHelper.java")
            .delete(TEST + "/app/OldTest.java")
            .javaClass(TEST, "NewHelper", "")
            .javaClass(TEST, "NewTest", "NewHelper helper;")
            .compile(MODULE)
            .commit();

    var selection = analyze(project);

    assertThat(selection.changedFiles()).hasSize(4);
    assertThat(classNames(selection)).containsExactly("app.NewTest");
  }

  @Test
  void selectsTestsThatNameChangedResources() {
    var resources = "api/src/test/resources/";
    var project =
        FixtureProject.create(folder)
            .write(resources + "data/movies.json", "1")
            .write(resources + "application.yml", "1")
            .javaClass(TEST, "Reader", "String file = \"data/movies.json\";")
            .javaClass(TEST, "MovieTest", "Reader reader;")
            .javaClass(TEST, "OldMovieTest", "String file = \"old-movies.json\";")
            .javaClass(TEST, "BackupTest", "String file = \"movies.json.bak\";")
            .compile(MODULE)
            .commitAndBranch()
            .write(resources + "data/movies.json", "2")
            .write(resources + "application.yml", "2");

    assertThat(classNames(analyze(project))).containsExactly("app.MovieTest");
  }

  // --- Skip patterns ---

  @Test
  void selectsNothingForDocumentation() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "MovieTest", "String file = \"log.md\";")
            .write("docs/log.md", "1")
            .commitAndBranch()
            .write("docs/log.md", "2");

    var selection = analyze(project);

    assertThat(selection.tests()).isEmpty();
    assertThat(selection.changedFiles()).containsExactly("docs/log.md");
    assertThat(selection.skippedFiles()).containsExactly("docs/log.md");
    assertThat(warnings).as("nothing is compiled, and nothing needs to be").isEmpty();
  }

  @Test
  void leavesOutSkippedHelpersAndSkippedTests() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Skipped", "")
            .javaClass(TEST, "Helper", "")
            .javaClass(TEST, "FirstTest", "Skipped helper;")
            .javaClass(TEST, "SecondTest", "Helper helper;")
            .javaClass(TEST, "SlowTest", "Helper helper;")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Skipped.java", "// changed\n")
            .append(TEST + "/app/Helper.java", "// changed\n")
            .append(TEST + "/app/SlowTest.java", "// changed\n");

    var selection =
        analyze(project.options(MODULE).skipPatterns(List.of("**/Skipped.java", "**/Slow*.java")));

    assertThat(classNames(selection)).containsExactly("app.SecondTest");
  }

  // --- Sampling ---

  @Test
  void samplesAffectedTestsAndKeepsChangedOnesFirst() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Helper", "")
            .javaClass(TEST, "ATest", "Helper helper;")
            .javaClass(TEST, "BTest", "Helper helper;")
            .javaClass(TEST, "CTest", "Helper helper;")
            .javaClass(TEST, "DTest", "")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Helper.java", "// changed\n")
            .append(TEST + "/app/DTest.java", "// changed\n");

    var half = analyze(project.options(MODULE).percentage(50));
    var little = analyze(project.options(MODULE).percentage(1));

    assertThat(classNames(half)).containsExactly("app.DTest", "app.ATest");
    assertThat(half.affectedTests()).hasSize(4);
    assertThat(classNames(little)).containsExactly("app.DTest");
  }

  // --- Unreadable dependencies ---

  @Test
  void selectsOnlyChangedTestsAndWarnsWithoutCompiledClasses() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Helper", "")
            .javaClass(TEST, "UserTest", "Helper helper;")
            .javaClass(TEST, "EditedTest", "")
            .commitAndBranch()
            .append(TEST + "/app/Helper.java", "// changed\n")
            .append(TEST + "/app/EditedTest.java", "// changed\n");

    var selection = analyze(project);

    assertThat(classNames(selection)).containsExactly("app.EditedTest");
    assertThat(selection.dependenciesRead()).isFalse();
    assertThat(warnings).singleElement().asString().contains("No compiled classes", "api/src/test");
  }

  @Test
  void selectsOnlyChangedTestsAndWarnsForDamagedClasses() throws IOException {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Helper", "")
            .javaClass(TEST, "UserTest", "Helper helper;")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Helper.java", "// changed\n");
    var damaged = project.classFolder(MODULE, "test").resolve("app/UserTest.class");
    var bytes = Files.readAllBytes(damaged);
    Files.write(damaged, Arrays.copyOf(bytes, bytes.length / 2));

    var selection = analyze(project);

    assertThat(selection.tests()).isEmpty();
    assertThat(selection.dependenciesRead()).isFalse();
    assertThat(warnings).singleElement().asString().contains("UserTest.class");
  }

  @Test
  void warnsAboutUncompiledFilesAndStillFollowsTheRest() {
    var project =
        FixtureProject.create(folder)
            .javaClass(TEST, "Helper", "")
            .javaClass(TEST, "MovieTest", "Helper helper;")
            .compile(MODULE)
            .commitAndBranch()
            .append(TEST + "/app/Helper.java", "// changed\n")
            .javaClass(TEST, "Fresh", "")
            .write(TEST + "/app/package-info.java", "package app;");

    assertThat(classNames(analyze(project))).containsExactly("app.MovieTest");
    assertThat(warnings)
        .singleElement()
        .asString()
        .contains(TEST + "/app/Fresh.java")
        .doesNotContain("package-info");
  }

  @Test
  void analyzesSeveralProjectsAtOnce() throws IOException {
    var projects = new CopyOnWriteArrayList<FixtureProject>();
    for (var i = 0; i < 4; i++) {
      projects.add(
          FixtureProject.create(Files.createDirectory(folder.resolve("p" + i)))
              .javaClass(TEST, "Helper", "")
              .javaClass(TEST, "Movie" + i + "Test", "Helper helper;")
              .compile(MODULE)
              .commitAndBranch()
              .append(TEST + "/app/Helper.java", "// changed\n"));
    }

    var running =
        projects.stream()
            .map(project -> CompletableFuture.supplyAsync(() -> classNames(analyze(project))))
            .toList();

    for (var i = 0; i < running.size(); i++) {
      assertThat(running.get(i).join()).containsExactly("app.Movie" + i + "Test");
    }
  }

  private static BurnInModule module() {
    return BurnInModule.gradle(":api", Path.of(MODULE));
  }

  private static BurnInSelection analyze(FixtureProject project) {
    return analyze(project.options(MODULE));
  }

  private static BurnInSelection analyze(BurnInOptions.Builder options) {
    return new BurnInAnalyzer(options.build()).analyze();
  }

  private static List<String> classNames(BurnInSelection selection) {
    return selection.tests().stream().map(AffectedTest::className).toList();
  }
}
