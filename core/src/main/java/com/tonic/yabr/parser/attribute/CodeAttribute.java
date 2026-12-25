package com.tonic.yabr.parser.attribute;

import com.tonic.yabr.parser.visitor.AbstractMethodVisitor;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.table.ExceptionTableEntry;
import com.tonic.yabr.util.Logger;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The Code attribute: a method's bytecode, stack/local sizes, exception table, and nested attributes.
 */
public class CodeAttribute extends Attribute
{
    private int maxStack, maxLocals;
    private byte[] code;
    private List<ExceptionTableEntry> exceptionTable = new ArrayList<>();
    private List<Attribute> attributes = new ArrayList<>();

    /**
     * Creates the attribute shell for parsing, attached to a member.
     * @param name the attribute name
     * @param parent the member the attribute belongs to
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public CodeAttribute(String name, MemberEntry parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
    }

    /**
     * Creates the attribute shell for parsing, attached to a class.
     * @param name the attribute name
     * @param parent the class the attribute belongs to
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public CodeAttribute(String name, ClassFile parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
    }

    /**
     * @return the max stack
     */
    public int getMaxStack()
    {
        return maxStack;
    }

    /**
     * @return the max locals
     */
    public int getMaxLocals()
    {
        return maxLocals;
    }

    /**
     * @return the code
     */
    public byte[] getCode()
    {
        return code;
    }

    /**
     * @return the exception table
     */
    public List<ExceptionTableEntry> getExceptionTable()
    {
        return exceptionTable;
    }

    /**
     * @return the attributes
     */
    public List<Attribute> getAttributes()
    {
        return attributes;
    }

    /**
     * @param maxStack the operand stack size limit
     */
    public void setMaxStack(int maxStack)
    {
        this.maxStack = maxStack;
    }

    /**
     * @param maxLocals the local variable slot count
     */
    public void setMaxLocals(int maxLocals)
    {
        this.maxLocals = maxLocals;
    }

    /**
     * @param code the raw bytecode
     */
    public void setCode(byte[] code)
    {
        this.code = code;
    }

    /**
     * @param attributes the nested code attributes
     */
    public void setAttributes(List<Attribute> attributes)
    {
        this.attributes = attributes;
    }

    @Override
    public void read(ClassFile classFile, int length)
    {
        int startIndex = classFile.getIndex();

        this.maxStack = classFile.readUnsignedShort();
        this.maxLocals = classFile.readUnsignedShort();

        long codeLengthLong = classFile.readUnsignedInt();
        if (codeLengthLong > Integer.MAX_VALUE)
        {
            throw new IllegalArgumentException("Code attribute code_length too large: " + codeLengthLong);
        }
        int codeLength = (int) codeLengthLong;

        if (classFile.getLength() - classFile.getIndex() < codeLength)
        {
            throw new IllegalArgumentException("Not enough bytes to read code array. Requested: "
                    + codeLength + ", Available: " + (classFile.getLength() - classFile.getIndex()));
        }

        this.code = new byte[codeLength];
        classFile.readBytes(this.code, 0, codeLength);

        int exceptionTableLength = classFile.readUnsignedShort();
        this.exceptionTable = new ArrayList<>(exceptionTableLength);
        for (int i = 0; i < exceptionTableLength; i++)
        {
            int startPc = classFile.readUnsignedShort();
            int endPc = classFile.readUnsignedShort();
            int handlerPc = classFile.readUnsignedShort();
            int catchType = classFile.readUnsignedShort();
            exceptionTable.add(new ExceptionTableEntry(startPc, endPc, handlerPc, catchType));
        }

        int attributesCount = classFile.readUnsignedShort();
        this.attributes = new ArrayList<>(attributesCount);
        for (int i = 0; i < attributesCount; i++)
        {
            Attribute attribute = Attribute.get(classFile, getClassFile().getConstPool(), parent);
            this.attributes.add(attribute);
        }

        int bytesRead = classFile.getIndex() - startIndex;

        if (bytesRead != length)
        {
            Logger.error("Warning: CodeAttribute read mismatch. Expected: " + length + ", Read: " + bytesRead);
        }
    }

    /**
     * Sets the parent method entry for this code attribute.
     * @param methodEntry The parent method entry
     */
    public void setParent(MethodEntry methodEntry)
    {
        this.parent = methodEntry;
    }

    /**
     * Returns the class file that owns this code attribute.
     * @return the owning class file
     */
    @Override
    public ClassFile getClassFile()
    {
        return super.getClassFile();
    }

    /**
     * Returns the method that owns this code attribute, or {@code null} if its parent is not a method.
     * @return the owning method entry, or {@code null}
     */
    public MethodEntry getMethod()
    {
        return parent instanceof MethodEntry ? (MethodEntry) parent : null;
    }

    @Override
    protected void writeInfo(DataOutputStream dos) throws IOException
    {
        dos.writeShort(maxStack);
        dos.writeShort(maxLocals);
        dos.writeInt(code.length);
        dos.write(code);
        dos.writeShort(exceptionTable.size());

        for (ExceptionTableEntry entry : exceptionTable)
        {
            dos.writeShort(entry.getStartPc());
            dos.writeShort(entry.getEndPc());
            dos.writeShort(entry.getHandlerPc());
            dos.writeShort(entry.getCatchType());
        }

        dos.writeShort(attributes.size());

        for (Attribute attr : attributes)
        {
            attr.write(dos);
        }
    }

    @Override
    public void updateLength()
    {
        int codeLength = (code != null) ? code.length : 0;

        int baseInfoSize = 2
                + 2
                + 4
                + codeLength
                + 2
                + (exceptionTable.size() * 8)
                + 2;

        int subAttributesSize = 0;
        for (Attribute attr : attributes)
        {
            subAttributesSize += 6 + attr.length;
        }

        this.length = baseInfoSize + subAttributesSize;
    }

    @Override
    public String toString()
    {
        return "CodeAttribute{" +
                "maxStack=" + maxStack +
                ", maxLocals=" + maxLocals +
                ", codeLength=" + code.length +
                ", exceptionTableSize=" + exceptionTable.size() +
                ", attributesCount=" + attributes.size() +
                '}';
    }

    /**
     * Accepts a visitor for bytecode analysis.
     * @param abstractMethodVisitor The visitor to accept
     */
    public void accept(AbstractMethodVisitor abstractMethodVisitor)
    {
        abstractMethodVisitor.visit(this);
    }
}
