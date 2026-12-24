package com.tonic.yabr.analysis.ssa.value;

import com.tonic.yabr.analysis.ssa.type.IRType;
import com.tonic.yabr.analysis.ssa.type.ReferenceType;

import java.util.Objects;

/**
 * Represents a string constant.
 */
public final class StringConstant extends Constant
{

    private final String value;

    /**
     * Creates a string constant with the given value.
     * @param value the string value
     */
    public StringConstant(String value)
    {
        this.value = value;
    }

    @Override
    public IRType getType()
    {
        return ReferenceType.STRING;
    }

    @Override
    public String getValue()
    {
        return value;
    }

    @Override
    public String toString()
    {
        return "\"" + escape(value) + "\"";
    }

    private static String escape(String s)
    {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray())
        {
            switch (c)
            {
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                default:
                    sb.append(c);
                    break;
            }
        }
        return sb.toString();
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o) return true;
        if (!(o instanceof StringConstant)) return false;
        StringConstant that = (StringConstant) o;
        return Objects.equals(value, that.value);
    }

    @Override
    public int hashCode()
    {
        return value != null ? value.hashCode() : 0;
    }
}
