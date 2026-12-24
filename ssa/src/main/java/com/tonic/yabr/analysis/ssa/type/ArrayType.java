package com.tonic.yabr.analysis.ssa.type;

import java.util.Objects;

/**
 * Represents an array type.
 */
public final class ArrayType implements IRType
{

    private final IRType elementType;
    private final int dimensions;

    /**
     * Creates an array type with specified element type and dimensions.
     * @param elementType the element type
     * @param dimensions the number of dimensions
     */
    public ArrayType(IRType elementType, int dimensions)
    {
        if (dimensions < 1)
        {
            throw new IllegalArgumentException("Array must have at least 1 dimension");
        }
        this.elementType = elementType;
        this.dimensions = dimensions;
    }

    /**
     * Creates a single-dimensional array type.
     * @param elementType the element type
     */
    public ArrayType(IRType elementType)
    {
        this(elementType, 1);
    }

    /**
     * @return the element type
     */
    public IRType getElementType()
    {
        return elementType;
    }

    /**
     * @return the dimensions
     */
    public int getDimensions()
    {
        return dimensions;
    }

    /**
     * Creates an array type from a descriptor string.
     * @param descriptor the array descriptor
     * @return the array type
     */
    public static ArrayType fromDescriptor(String descriptor)
    {
        int dims = 0;
        while (dims < descriptor.length() && descriptor.charAt(dims) == '[')
        {
            dims++;
        }
        if (dims == 0)
        {
            throw new IllegalArgumentException("Not an array descriptor: " + descriptor);
        }

        String elementDesc = descriptor.substring(dims);
        IRType element = IRType.fromDescriptor(elementDesc);
        return new ArrayType(element, dims);
    }

    @Override
    public String getDescriptor()
    {
        return "[".repeat(dimensions) + elementType.getDescriptor();
    }

    @Override
    public int getSize()
    {
        return 1;
    }

    @Override
    public boolean isReference()
    {
        return true;
    }

    @Override
    public boolean isPrimitive()
    {
        return false;
    }

    @Override
    public boolean isVoid()
    {
        return false;
    }

    @Override
    public boolean isArray()
    {
        return true;
    }

    @Override
    public boolean isTwoSlot()
    {
        return false;
    }

    /**
     * Gets the base element type for multi-dimensional arrays.
     * @return the innermost element type
     */
    public IRType getBaseElementType()
    {
        if (elementType instanceof ArrayType)
        {
            ArrayType arr = (ArrayType) elementType;
            return arr.getBaseElementType();
        }
        return elementType;
    }

    @Override
    public String toString()
    {
        return elementType.toString() + "[]".repeat(dimensions);
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o) return true;
        if (!(o instanceof ArrayType)) return false;
        ArrayType that = (ArrayType) o;
        return dimensions == that.dimensions && Objects.equals(elementType, that.elementType);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(elementType, dimensions);
    }
}
