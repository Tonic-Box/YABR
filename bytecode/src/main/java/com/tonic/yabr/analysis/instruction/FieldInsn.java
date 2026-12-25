package com.tonic.yabr.analysis.instruction;

/**
 * Common supertype for the field access instructions - {@link GetFieldInstruction} and {@link PutFieldInstruction}.
 */
public interface FieldInsn
{

    /**
     * @return the internal name of the class that owns the accessed field
     */
    String getOwnerClass();

    /**
     * @return the accessed field's name
     */
    String getFieldName();

    /**
     * @return the accessed field's descriptor
     */
    String getFieldDescriptor();

    /**
     * @return true if this is a {@code getstatic} or {@code putstatic}
     */
    boolean isStatic();
}
