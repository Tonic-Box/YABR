package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.expr.Expression;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Base interface for handling expressions during AST editing.
 */
@FunctionalInterface
public interface ExpressionHandler
{

    /**
     * Handle an expression during AST traversal.
     * @param ctx  the editing context with utilities and method info
     * @param expr the expression being visited
     * @return the replacement action (keep, replace, remove, etc.)
     */
    Replacement handle(EditorContext ctx, Expression expr);
}
