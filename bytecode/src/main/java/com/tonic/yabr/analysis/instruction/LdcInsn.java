package com.tonic.yabr.analysis.instruction;

import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.ClassRefItem;
import com.tonic.yabr.parser.constpool.DoubleItem;
import com.tonic.yabr.parser.constpool.FloatItem;
import com.tonic.yabr.parser.constpool.IntegerItem;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.LongItem;
import com.tonic.yabr.parser.constpool.StringRefItem;
import com.tonic.yabr.type.TypeDescriptor;

/**
 * Common supertype for the constant load instructions - {@link LdcInstruction}, {@link LdcWInstruction}, and {@link
 * Ldc2WInstruction}.
 */
public interface LdcInsn
{

    /**
     * @return the constant pool index of the loaded entry
     */
    int getCpIndex();

    /**
     * @return the constant pool the index refers to
     */
    ConstPool getConstPool();

    /**
     * @return the loaded Integer, Long, Float, Double or String, a {@link TypeDescriptor} for a class constant, or
     * null for any other entry
     */
    default Object getConstant()
    {
        ConstPool constPool = getConstPool();
        Item<?> item = getCpIndex() > 0 ? constPool.getItem(getCpIndex()) : null;
        if (item instanceof StringRefItem)
        {
            return constPool.getItem(((StringRefItem) item).getValue()).getValue();
        }
        if (item instanceof ClassRefItem)
        {
            String name = constPool.getClassName(getCpIndex());
            return name.startsWith("[") ? TypeDescriptor.parse(name) : TypeDescriptor.forClass(name);
        }
        boolean number = item instanceof IntegerItem || item instanceof LongItem || item instanceof FloatItem || item instanceof DoubleItem;
        return number ? item.getValue() : null;
    }
}
