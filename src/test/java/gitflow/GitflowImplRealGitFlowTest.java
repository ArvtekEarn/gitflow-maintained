package gitflow;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.HeavyPlatformTestCase;
import git4idea.commands.GitCommandResult;
import git4idea.commands.GitLineHandlerListener;
import git4idea.repo.GitRepository;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/**
 * End-to-end: runs the plugin's own {@link GitflowImpl} (the command lines the actions build) inside a headless IDE,
 * through git4idea's handler, against a real git repository and the real `git flow` (AVH) on PATH.
 * Skipped when `git flow` is not installed.
 */
public class GitflowImplRealGitFlowTest extends HeavyPlatformTestCase {
    private static final GitLineHandlerListener[] NO_LISTENERS = new GitLineHandlerListener[0];
    private File dir;
    private GitRepository repo;
    private final GitflowImpl gitflow = new GitflowImpl();

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        dir = Files.createTempDirectory("gitflow-e2e").toFile();
        sh("git", "init", "-q", "-b", "main");
        sh("git", "config", "user.email", "test@example.com");
        sh("git", "config", "user.name", "Test");
        sh("git", "commit", "-q", "--allow-empty", "-m", "initial");
        VirtualFile root = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(dir);
        assertNotNull(root);
        repo = fakeRepository(root);
    }

    private boolean gitFlowInstalled() throws Exception {
        try {
            Process p = new ProcessBuilder("git", "flow", "version").redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return p.waitFor() == 0 && out.contains("AVH");
        } catch (Exception e) {
            return false;
        }
    }

    private GitRepository fakeRepository(VirtualFile root) {
        // GitflowImpl only needs getProject/getRoot/getRemotes: avoids registering a VCS mapping in the test project
        return (GitRepository) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{GitRepository.class},
                (proxy, m, args) -> switch (m.getName()) {
                    case "getProject" -> getProject();
                    case "getRoot" -> root;
                    case "getRemotes" -> Collections.emptyList();
                    case "toString" -> "fake repo " + root.getPath();
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(m.getName());
                });
    }

    private String sh(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).directory(dir).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(String.join(" ", cmd) + " → " + out, 0, p.waitFor());
        return out.trim();
    }

    /** git4idea refuses to run git on the EDT; the test thread is the EDT. */
    private GitCommandResult run(Callable<GitCommandResult> c) throws Exception {
        GitCommandResult r = ApplicationManager.getApplication().executeOnPooledThread(c).get(60, TimeUnit.SECONDS);
        assertTrue("git flow failed: " + r.getErrorOutputAsJoinedString() + " / " + r.getOutputAsJoinedString(), r.success());
        return r;
    }

    private String config(String key) throws Exception {
        return sh("git", "config", "--get", key);
    }

    private List<String> branches() throws Exception {
        return Arrays.asList(sh("git", "for-each-ref", "--format=%(refname:short)", "refs/heads").split("\n"));
    }

    private void commitFile(String name) throws Exception {
        Files.writeString(new File(dir, name).toPath(), name);
        sh("git", "add", name);
        sh("git", "commit", "-q", "-m", "add " + name);
    }

    private static GitflowInitOptions custom() {
        GitflowInitOptions o = new GitflowInitOptions();
        o.setUseDefaults(false);
        o.setProductionBranch("main");
        o.setDevelopmentBranch("dev");
        o.setFeaturePrefix("feat/");
        o.setBugfixPrefix("fix/");
        o.setReleasePrefix("rel/");
        o.setHotfixPrefix("hot/");
        o.setSupportPrefix("sup/");
        o.setVersionPrefix("v");
        return o;
    }

    public void testVersion() throws Exception {
        if (!gitFlowInstalled()) return;
        // version() runs in the project base path; point it at the repo through a run in that dir instead
        assertTrue(sh("git", "flow", "version").contains("AVH"));
    }

    public void testInitWithDefaults() throws Exception {
        if (!gitFlowInstalled()) return;
        GitflowInitOptions o = new GitflowInitOptions();
        o.setUseDefaults(true);
        run(() -> gitflow.initRepo(repo, o, NO_LISTENERS));
        assertEquals("main", config("gitflow.branch.master"));
        assertEquals("develop", config("gitflow.branch.develop"));
        assertEquals("feature/", config("gitflow.prefix.feature"));
        assertTrue(branches().contains("develop"));
    }

    public void testInitWithCustomNames() throws Exception {
        if (!gitFlowInstalled()) return;
        run(() -> gitflow.initRepo(repo, custom(), NO_LISTENERS));
        assertEquals("dev", config("gitflow.branch.develop"));
        assertEquals("feat/", config("gitflow.prefix.feature"));
        assertEquals("fix/", config("gitflow.prefix.bugfix"));
        assertEquals("rel/", config("gitflow.prefix.release"));
        assertEquals("hot/", config("gitflow.prefix.hotfix"));
        assertEquals("sup/", config("gitflow.prefix.support"));
        assertEquals("v", config("gitflow.prefix.versiontag"));
        assertTrue(branches().contains("dev"));
    }

    public void testReInitWithCustomNamesKeepsThem() throws Exception {
        if (!gitFlowInstalled()) return;
        GitflowInitOptions d = new GitflowInitOptions();
        d.setUseDefaults(true);
        run(() -> gitflow.initRepo(repo, d, NO_LISTENERS));
        GitflowInitOptions o = custom();
        o.setDevelopmentBranch("develop");
        o.setVersionPrefix("");
        run(() -> gitflow.reInitRepo(repo, o, NO_LISTENERS));
        assertEquals("feat/", config("gitflow.prefix.feature"));
        assertEquals("rel/", config("gitflow.prefix.release"));
        assertEquals("", sh("git", "config", "gitflow.prefix.versiontag"));
    }

    public void testFeatureReleaseHotfixBugfixFlows() throws Exception {
        if (!gitFlowInstalled()) return;
        run(() -> gitflow.initRepo(repo, custom(), NO_LISTENERS));
        PropertiesComponent.getInstance(getProject()).setValue("FEATURE_noFastForward_active", true);

        // feature start/finish (with --no-ff from the plugin's options)
        run(() -> gitflow.startFeature(repo, "login", null, NO_LISTENERS));
        assertEquals("feat/login", sh("git", "branch", "--show-current"));
        commitFile("login.txt");
        run(() -> gitflow.finishFeature(repo, "login", NO_LISTENERS));
        assertEquals("dev", sh("git", "branch", "--show-current"));
        assertFalse(branches().contains("feat/login"));
        assertTrue(sh("git", "log", "--merges", "--oneline", "dev").contains("feat/login"));

        // bugfix start/finish
        run(() -> gitflow.startBugfix(repo, "typo", null, NO_LISTENERS));
        assertEquals("fix/typo", sh("git", "branch", "--show-current"));
        commitFile("typo.txt");
        run(() -> gitflow.finishBugfix(repo, "typo", NO_LISTENERS));
        assertFalse(branches().contains("fix/typo"));

        // release start/finish with a tag message containing spaces
        run(() -> gitflow.startRelease(repo, "1.0.0", NO_LISTENERS));
        assertEquals("rel/1.0.0", sh("git", "branch", "--show-current"));
        run(() -> gitflow.finishRelease(repo, "1.0.0", "Release 1.0.0 tag", NO_LISTENERS));
        assertFalse(branches().contains("rel/1.0.0"));
        assertTrue(sh("git", "tag", "-n1").contains("Release 1.0.0 tag"));
        assertTrue(sh("git", "tag").contains("v1.0.0"));
        assertEquals("", sh("git", "log", "--oneline", "main..dev", "--", "login.txt"));
        assertTrue(new String(sh("git", "show", "main:login.txt").getBytes()).contains("login"));

        // hotfix start/finish, tagged, merged back to dev
        run(() -> gitflow.startHotfix(repo, "1.0.1", null, NO_LISTENERS));
        assertEquals("hot/1.0.1", sh("git", "branch", "--show-current"));
        commitFile("hotfix.txt");
        run(() -> gitflow.finishHotfix(repo, "1.0.1", "Hotfix 1.0.1", NO_LISTENERS));
        assertTrue(sh("git", "tag").contains("v1.0.1"));
        assertEquals("hotfix.txt", sh("git", "show", "dev:hotfix.txt"));
        assertFalse(branches().contains("hot/1.0.1"));

        // release finish with "don't tag" option
        PropertiesComponent.getInstance(getProject()).setValue("RELEASE_dontTag_active", true);
        run(() -> gitflow.startRelease(repo, "1.1.0", NO_LISTENERS));
        run(() -> gitflow.finishRelease(repo, "1.1.0", "unused", NO_LISTENERS));
        assertFalse(sh("git", "tag").contains("v1.1.0"));
    }
}
