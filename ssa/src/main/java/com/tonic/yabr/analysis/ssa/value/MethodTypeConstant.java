package com.tonic.yabr.analysis.ssa.value;

import com.tonic.yabr.analysis.ssa.type.IRType;
import com.tonic.yabr.analysis.ssa.type.ReferenceType;

import java.util.Objects;

/**
 * Represents a MethodType constant loaded via ldc.
 */
public final class MethodTypeConstant extends Constant
{

    private final String descriptor;  // Method descriptor, e.g., "(II)V"

    /**
     * Creates a MethodType constant.
     * @param descriptor the method descriptor
     */
    public MethodTypeConstant(String descriptor)
    {
        this.descriptor = descriptor;
    }

    /**
     * @return the descriptor
     */
    public String getDescriptor()
    {
        return descriptor;
    }

    @Override
    public IRType getType()
    {
        return new ReferenceType("java/lang/invoke/MethodType");
    }

    @Override
    public Object getValue()
    {
        return descriptor;
    }

    @Override
    public String toString()
    {
        return "MethodType[" + descriptor + "]";
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o) return true;
        if (!(o instanceof MethodTypeConstant)) return false;
        MethodTypeConstant that = (MethodTypeConstant) o;
        return Objects.equals(descriptor, that.descriptor);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(descriptor);
    }
}
