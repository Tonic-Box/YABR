package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.stmt.Statement;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for loop statements (for, while, do-while, for-each).
 */
@FunctionalInterface
public interface LoopHandler
{

    /**
     * Handle a loop statement.
     * @param ctx  the editing context
     * @param loop the loop statement
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, Statement loop);
}
