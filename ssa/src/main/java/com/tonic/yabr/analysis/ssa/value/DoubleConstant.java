package com.tonic.yabr.analysis.ssa.value;

import com.tonic.yabr.analysis.ssa.type.IRType;
import com.tonic.yabr.analysis.ssa.type.PrimitiveType;

/**
 * Represents a double constant.
 */
public final class DoubleConstant extends Constant
{

    public static final DoubleConstant ZERO = new DoubleConstant(0.0);
    public static final DoubleConstant ONE = new DoubleConstant(1.0);

    private final double value;

    /**
     * Creates a double constant with the given value.
     * @param value the double value
     */
    public DoubleConstant(double value)
    {
        this.value = value;
    }

    /**
     * Creates a double constant, using cached instances for common values.
     * @param value the double value
     * @return a DoubleConstant instance
     */
    public static DoubleConstant of(double value)
    {
        if (Double.doubleToRawLongBits(value) == 0L) return ZERO;
        if (value == 1.0) return ONE;
        return new DoubleConstant(value);
    }

    @Override
    public IRType getType()
    {
        return PrimitiveType.DOUBLE;
    }

    @Override
    public Double getValue()
    {
        return value;
    }

    @Override
    public String toString()
    {
        return String.valueOf(value);
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o) return true;
        if (!(o instanceof DoubleConstant)) return false;
        DoubleConstant that = (DoubleConstant) o;
        return Double.compare(value, that.value) == 0;
    }

    @Override
    public int hashCode()
    {
        return Double.hashCode(value);
    }
}
