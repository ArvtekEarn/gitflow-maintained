package gitflow.actions;

import com.intellij.openapi.actionSystem.ActionPlaces;
import com.intellij.openapi.actionSystem.ex.ActionUtil;
import com.intellij.openapi.actionSystem.impl.SimpleDataContext;
import com.intellij.openapi.project.Project;
import git4idea.actions.GitResolveConflictsAction;

/**
 * All actions associated with Gitflow
 *
 * @author Opher Vishnia / opherv.com / opherv@gmail.com
 */
public class GitflowActions {

    /** Opens Git's merge-conflict resolver for the project (2025.3+: through ActionUtil, no hand-made DataContext). */
    public static void runMergeTool(Project project){
        ActionUtil.invokeAction(new GitResolveConflictsAction(), SimpleDataContext.getProjectContext(project),
                ActionPlaces.UNKNOWN, null, null);
    }
}
