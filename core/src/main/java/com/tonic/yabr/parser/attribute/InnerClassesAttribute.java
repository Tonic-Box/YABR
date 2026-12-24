package com.tonic.yabr.parser.attribute;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.attribute.table.InnerClassEntry;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The InnerClasses attribute: entries describing nested-class relationships.
 */
public class InnerClassesAttribute extends Attribute
{
    private List<InnerClassEntry> classes;

    /**
     * Creates the attribute shell for parsing, attached to a member.
     * @param name the attribute name
     * @param parent the member the attribute belongs to
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public InnerClassesAttribute(String name, MemberEntry parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
        this.classes = new ArrayList<>();
    }

    /**
     * Creates the attribute shell for parsing, attached to a class.
     * @param name the attribute name
     * @param parent the class the attribute belongs to
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public InnerClassesAttribute(String name, ClassFile parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
        this.classes = new ArrayList<>();
    }

    /**
     * @return the classes
     */
    public List<InnerClassEntry> getClasses()
    {
        return classes;
    }

    @Override
    public void read(ClassFile classFile, int length)
    {
        if (length < 2)
        {
            throw new IllegalArgumentException("InnerClasses attribute length must be at least 2, found: " + length);
        }
        int numberOfClasses = classFile.readUnsignedShort();
        if (length != 2 + 8 * numberOfClasses)
        {
            throw new IllegalArgumentException("Invalid InnerClasses attribute length. Expected: " + (2 + 8 * numberOfClasses) + ", Found: " + length);
        }
        this.classes = new ArrayList<>(numberOfClasses);
        for (int i = 0; i < numberOfClasses; i++)
        {
            int innerClassInfoIndex = classFile.readUnsignedShort();
            int outerClassInfoIndex = classFile.readUnsignedShort();
            int innerNameIndex = classFile.readUnsignedShort();
            int innerClassAccessFlags = classFile.readUnsignedShort();
            classes.add(new InnerClassEntry(classFile.getConstPool(), innerClassInfoIndex, outerClassInfoIndex, innerNameIndex, innerClassAccessFlags));
        }
    }

    @Override
    protected void writeInfo(DataOutputStream dos) throws IOException
    {
        dos.writeShort(classes.size());
        for (InnerClassEntry entry : classes)
        {
            dos.writeShort(entry.getInnerClassInfoIndex());
            dos.writeShort(entry.getOuterClassInfoIndex());
            dos.writeShort(entry.getInnerNameIndex());
            dos.writeShort(entry.getInnerClassAccessFlags());
        }
    }

    @Override
    public void updateLength()
    {
        this.length = 2 + (classes.size() * 8);
    }

    @Override
    public String toString()
    {
        StringBuilder sb = new StringBuilder("InnerClassesAttribute{classes=[");
        for (InnerClassEntry entry : classes)
        {
            sb.append(entry).append(", ");
        }
        if (!classes.isEmpty())
        {
            sb.setLength(sb.length() - 2);
        }
        sb.append("]}");
        return sb.toString();
    }
}
