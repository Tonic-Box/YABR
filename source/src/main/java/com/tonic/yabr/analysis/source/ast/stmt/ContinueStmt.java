package com.tonic.yabr.analysis.source.ast.stmt;

import com.tonic.yabr.analysis.source.ast.ASTNode;
import com.tonic.yabr.analysis.source.ast.SourceLocation;
import com.tonic.yabr.analysis.source.visitor.SourceVisitor;

/**
 * A continue statement with an optional target label.
 */
public final class ContinueStmt implements Statement
{

    private String targetLabel;
    private SourceLocation location;
    private ASTNode parent;

    /**
     * Creates a continue statement.
     * @param targetLabel label to continue to, or null for an unlabeled continue
     * @param location source location, or null for unknown
     */
    public ContinueStmt(String targetLabel, SourceLocation location)
    {
        this.targetLabel = targetLabel;
        this.location = location != null ? location : SourceLocation.UNKNOWN;
    }

    /**
     * Creates a continue statement with an unknown location.
     * @param targetLabel label to continue to, or null for an unlabeled continue
     */
    public ContinueStmt(String targetLabel)
    {
        this(targetLabel, SourceLocation.UNKNOWN);
    }

    /**
     * Creates an unlabeled continue statement.
     */
    public ContinueStmt()
    {
        this(null, SourceLocation.UNKNOWN);
    }

    /**
     * @return the target label
     */
    public String getTargetLabel()
    {
        return targetLabel;
    }

    /**
     * Sets the label this continue targets.
     * @param targetLabel the new target label, or null for an unlabeled continue
     */
    public void setTargetLabel(String targetLabel)
    {
        this.targetLabel = targetLabel;
    }

    /**
     * @return the location
     */
    public SourceLocation getLocation()
    {
        return location;
    }

    /**
     * @return the parent
     */
    public ASTNode getParent()
    {
        return parent;
    }

    /**
     * Sets the enclosing AST node.
     * @param parent the new parent node
     */
    public void setParent(ASTNode parent)
    {
        this.parent = parent;
    }

    /**
     * @return true if this continue targets a label
     */
    public boolean hasLabel()
    {
        return targetLabel != null;
    }

    @Override
    public <T> T accept(SourceVisitor<T> visitor)
    {
        return visitor.visitContinue(this);
    }

    @Override
    public String toString()
    {
        return targetLabel != null ? "continue " + targetLabel : "continue";
    }

    @Override
    public void setLocation(SourceLocation location)
    {
        this.location = location != null ? location : SourceLocation.UNKNOWN;
    }
}
