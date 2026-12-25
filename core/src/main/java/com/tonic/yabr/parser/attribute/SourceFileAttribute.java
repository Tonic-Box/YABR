package com.tonic.yabr.parser.attribute;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.Utf8Item;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * The SourceFile attribute: the constant-pool index of the source file name Utf8.
 */
public class SourceFileAttribute extends Attribute
{
    private int sourceFileIndex;
    private final ClassFile classFile;

    /**
     * Creates the attribute shell for parsing.
     * @param classFile the class the attribute belongs to
     * @param name the attribute name
     * @param parent the member the attribute belongs to, or null for a class-level attribute
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public SourceFileAttribute(ClassFile classFile, String name, MemberEntry parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
        this.classFile = classFile;
    }

    /**
     * @return the source file index
     */
    public int getSourceFileIndex()
    {
        return sourceFileIndex;
    }

    /**
     * @return the class file
     */
    public ClassFile getClassFile()
    {
        return classFile;
    }

    @Override
    public void read(ClassFile classFile, int length)
    {
        if (length != 2)
        {
            throw new IllegalArgumentException("SourceFile attribute length must be 2, found: " + length);
        }
        this.sourceFileIndex = classFile.readUnsignedShort();
    }

    @Override
    protected void writeInfo(DataOutputStream dos) throws IOException
    {
        dos.writeShort(sourceFileIndex);
    }

    @Override
    public void updateLength()
    {
        this.length = 2;
    }

    @Override
    public String toString()
    {
        String sourceFileName = resolveSourceFileName(sourceFileIndex);
        return "SourceFileAttribute{sourceFileName='" + sourceFileName + "'}";
    }

    /**
     * Helper method to retrieve the source file name from the constant pool.
     * @param sourceFileIndex The index of the Utf8Item in the constant pool.
     * @return The source file name as a String.
     */
    public String resolveSourceFileName(int sourceFileIndex)
    {
        Item<?> utf8Item = classFile
                .getConstPool()
                .getItem(sourceFileIndex);
        if (utf8Item instanceof Utf8Item)
        {
            return ((Utf8Item) utf8Item).getValue();
        }
        return "Unknown";
    }
}
