package com.tonic.yabr.analysis.instruction;

import com.tonic.yabr.analysis.visitor.AbstractBytecodeVisitor;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.*;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Represents the LDC_W instruction (0x13).
 */
public class LdcWInstruction extends Instruction implements LdcInsn
{
    private final int cpIndex;
    private final ConstPool constPool;

    /**
     * Constructs an LdcWInstruction.
     * @param constPool The constant pool associated with the class.
     * @param opcode    The opcode of the instruction.
     * @param offset    The bytecode offset of the instruction.
     * @param cpIndex   The constant pool index.
     */
    public LdcWInstruction(ConstPool constPool, int opcode, int offset, int cpIndex)
    {
        super(opcode, offset, 3);
        this.constPool = constPool;
        this.cpIndex = cpIndex;
    }

    /**
     * @return the cp index
     */
    @Override
    public int getCpIndex()
    {
        return cpIndex;
    }

    @Override
    public void accept(AbstractBytecodeVisitor visitor)
    {
        visitor.visit(this);
    }

    /**
     * Writes the LDC_W opcode and its operand to the DataOutputStream.
     * @param dos The DataOutputStream to write to.
     * @throws IOException If an I/O error occurs.
     */
    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeByte(opcode);
        dos.writeShort(cpIndex);
    }

    /**
     * Returns the change in stack size caused by this instruction.
     * @return The stack size change (pushes a reference or primitive).
     */
    @Override
    public int getStackChange()
    {
        if (cpIndex <= 0)
        {
            return 1;
        }
        Item<?> item = constPool.getItem(cpIndex);
        if (item instanceof DoubleItem || item instanceof LongItem)
        {
            return 2;
        }
        return 1;
    }

    /**
     * Returns the change in local variables caused by this instruction.
     * @return The local variables size change (none).
     */
    @Override
    public int getLocalChange()
    {
        return 0;
    }

    /**
     * Classifies the referenced constant-pool entry.
     * @return the constant kind, or UNKNOWN for an invalid index or unrecognized entry
     */
    public LdcInstruction.ConstantType getConstantType()
    {
        if (cpIndex <= 0)
        {
            return LdcInstruction.ConstantType.UNKNOWN;
        }
        Item<?> item = constPool.getItem(cpIndex);
        if (item instanceof IntegerItem)
        {
            return LdcInstruction.ConstantType.INTEGER;
        }
        else if (item instanceof FloatItem)
        {
            return LdcInstruction.ConstantType.FLOAT;
        }
        else if (item instanceof LongItem)
        {
            return LdcInstruction.ConstantType.LONG;
        }
        else if (item instanceof DoubleItem)
        {
            return LdcInstruction.ConstantType.DOUBLE;
        }
        else if (item instanceof StringRefItem)
        {
            return LdcInstruction.ConstantType.STRING;
        }
        else if (item instanceof ClassRefItem)
        {
            return LdcInstruction.ConstantType.CLASS;
        }
        else if (item instanceof MethodHandleItem)
        {
            return LdcInstruction.ConstantType.METHOD_HANDLE;
        }
        else if (item instanceof MethodTypeItem)
        {
            return LdcInstruction.ConstantType.METHOD_TYPE;
        }
        else if (item instanceof ConstantDynamicItem)
        {
            return LdcInstruction.ConstantType.DYNAMIC;
        }
        return LdcInstruction.ConstantType.UNKNOWN;
    }

    /**
     * @return the const pool
     */
    @Override
    public ConstPool getConstPool()
    {
        return constPool;
    }

    /**
     * Renders the referenced constant as display text.
     * @return the quoted string, numeric value, class name, or handle/type/dynamic description;
     *         an INVALID_CP_INDEX or "UnknownConstant" marker otherwise
     */
    public String resolveConstant()
    {
        if (cpIndex <= 0)
        {
            return "INVALID_CP_INDEX(" + cpIndex + ")";
        }
        Item<?> item = constPool.getItem(cpIndex);
        if (item instanceof StringRefItem)
        {
            return "\"" + ((StringRefItem) item).getValue() + "\"";
        }
        else if (item instanceof IntegerItem)
        {
            return String.valueOf(((IntegerItem) item).getValue());
        }
        else if (item instanceof FloatItem)
        {
            return String.valueOf(((FloatItem) item).getValue());
        }
        else if (item instanceof ClassRefItem)
        {
            return ((ClassRefItem) item).getClassName();
        }
        else if (item instanceof MethodHandleItem)
        {
            return "MethodHandle#" + cpIndex;
        }
        else if (item instanceof MethodTypeItem)
        {
            MethodTypeItem mtItem = (MethodTypeItem) item;
            Item<?> descItem = constPool.getItem(mtItem.getValue());
            if (descItem instanceof Utf8Item)
            {
                return "MethodType[" + ((Utf8Item) descItem).getValue() + "]";
            }
            return "MethodType#" + cpIndex;
        }
        else if (item instanceof ConstantDynamicItem)
        {
            ConstantDynamicItem cdItem = (ConstantDynamicItem) item;
            return "ConstantDynamic[" + cdItem.getName() + ":" + cdItem.getDescriptor() + "]";
        }
        else
        {
            return "UnknownConstant";
        }
    }

    /**
     * Returns a string representation of the instruction.
     * @return The mnemonic, constant pool index, and resolved constant.
     */
    @Override
    public String toString()
    {
        return String.format("LDC_W #%d // %s", cpIndex, resolveConstant());
    }
}
