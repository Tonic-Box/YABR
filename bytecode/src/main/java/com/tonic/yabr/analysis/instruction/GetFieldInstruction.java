package com.tonic.yabr.analysis.instruction;

import com.tonic.yabr.analysis.visitor.AbstractBytecodeVisitor;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.ClassRefItem;
import com.tonic.yabr.parser.constpool.FieldRefItem;
import com.tonic.yabr.parser.constpool.NameAndTypeRefItem;
import com.tonic.yabr.parser.constpool.Utf8Item;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Represents the JVM GETFIELD and GETSTATIC instructions.
 */
public class GetFieldInstruction extends Instruction implements FieldInsn
{
    private final FieldType type;
    private final int fieldIndex;
    private final ConstPool constPool;

    /**
     * The field-read kinds (instance GETFIELD vs static GETSTATIC), each pairing a JVM opcode with its mnemonic.
     */
    public enum FieldType
    {
        /**
         * Reads an instance field, popping the object reference to read it from.
         */
        GETFIELD(0xB4, "getfield"),
        /**
         * Reads a class-level field, taking no receiver off the stack.
         */
        GETSTATIC(0xB2, "getstatic");

        private final int opcode;
        private final String mnemonic;

        FieldType(int opcode, String mnemonic)
        {
            this.opcode = opcode;
            this.mnemonic = mnemonic;
        }

        /**
         * @return the opcode
         */
        public int getOpcode()
        {
            return opcode;
        }

        /**
         * @return the mnemonic
         */
        public String getMnemonic()
        {
            return mnemonic;
        }

        /**
         * Looks up the field-read kind for a JVM opcode.
         * @param opcode the JVM opcode
         * @return the matching kind, or null if the opcode is not GETFIELD or GETSTATIC
         */
        public static FieldType fromOpcode(int opcode)
        {
            for (FieldType type : FieldType.values())
            {
                if (type.opcode == opcode)
                {
                    return type;
                }
            }
            return null;
        }
    }

    /**
     * Constructs a GetFieldInstruction.
     * @param constPool The constant pool associated with the class.
     * @param opcode    The opcode of the instruction.
     * @param offset    The bytecode offset of the instruction.
     * @param fieldIndex The constant pool index for the field reference.
     * @throws IllegalArgumentException if the opcode is not GETFIELD or GETSTATIC
     */
    public GetFieldInstruction(ConstPool constPool, int opcode, int offset, int fieldIndex)
    {
        super(opcode, offset, 3);
        this.type = FieldType.fromOpcode(opcode);
        if (this.type == null)
        {
            throw new IllegalArgumentException("Invalid GetField opcode: " + opcode);
        }
        this.fieldIndex = fieldIndex;
        this.constPool = constPool;
    }

    /**
     * @return the field index
     */
    public int getFieldIndex()
    {
        return fieldIndex;
    }

    @Override
    public void accept(AbstractBytecodeVisitor visitor)
    {
        visitor.visit(this);
    }

    /**
     * Writes the get field opcode and its operand to the DataOutputStream.
     * @param dos The DataOutputStream to write to.
     * @throws IOException If an I/O error occurs.
     */
    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeByte(opcode);
        dos.writeShort(fieldIndex);
    }

    /**
     * Returns the change in stack size caused by this instruction.
     * @return The stack size change (depends on the field type).
     */
    @Override
    public int getStackChange()
    {
        FieldRefItem field = (FieldRefItem) constPool.getItem(fieldIndex);
        String desc = field.getDescriptor();
        if ("J".equals(desc) || "D".equals(desc))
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
     * Resolves and returns a string representation of the field.
     * @return The field as a string.
     */
    public String resolveField()
    {
        FieldRefItem field = (FieldRefItem) constPool.getItem(fieldIndex);
        return field.toString();
    }

    /**
     * Returns the field name.
     * @return The field name.
     */
    @Override
    public String getFieldName()
    {
        FieldRefItem field = (FieldRefItem) constPool.getItem(fieldIndex);
        int nameAndTypeIndex = field.getValue().getNameAndTypeIndex();
        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(nameAndTypeIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(nameAndType.getValue().getNameIndex());
        return utf8.getValue();
    }

    /**
     * Returns the field descriptor.
     * @return The field descriptor.
     */
    @Override
    public String getFieldDescriptor()
    {
        FieldRefItem field = (FieldRefItem) constPool.getItem(fieldIndex);
        int nameAndTypeIndex = field.getValue().getNameAndTypeIndex();
        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(nameAndTypeIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(nameAndType.getValue().getDescriptorIndex());
        return utf8.getValue();
    }

    /**
     * Returns the owner class name.
     * @return The owner class internal name.
     */
    @Override
    public String getOwnerClass()
    {
        FieldRefItem field = (FieldRefItem) constPool.getItem(fieldIndex);
        int classIndex = field.getValue().getClassIndex();
        ClassRefItem classRef = (ClassRefItem) constPool.getItem(classIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(classRef.getValue());
        return utf8.getValue();
    }

    /**
     * Returns whether this is a static field access.
     * @return true if GETSTATIC, false if GETFIELD.
     */
    @Override
    public boolean isStatic()
    {
        return type == FieldType.GETSTATIC;
    }

    /**
     * Returns a string representation of the instruction.
     * @return The mnemonic, field index, and resolved field.
     */
    @Override
    public String toString()
    {
        return String.format("%s #%d // %s", type.getMnemonic().toUpperCase(), fieldIndex, resolveField());
    }
}
