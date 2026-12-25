package com.tonic.yabr.parser.attribute;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.constpool.*;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * The EnclosingMethod attribute: the class and method enclosing a local or anonymous class.
 */
public class EnclosingMethodAttribute extends Attribute
{
    private int classIndex;
    private int methodIndex;

    /**
     * Creates the attribute shell for parsing, attached to a member.
     * @param name the attribute name
     * @param parent the member the attribute belongs to
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public EnclosingMethodAttribute(String name, MemberEntry parent, int nameIndex, int length)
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
    public EnclosingMethodAttribute(String name, ClassFile parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
    }

    /**
     * @return the class index
     */
    public int getClassIndex()
    {
        return classIndex;
    }

    /**
     * @return the method index
     */
    public int getMethodIndex()
    {
        return methodIndex;
    }

    @Override
    public void read(ClassFile classFile, int length)
    {
        if (length != 4)
        {
            throw new IllegalArgumentException("EnclosingMethod attribute length must be 4, found: " + length);
        }
        this.classIndex = classFile.readUnsignedShort();
        this.methodIndex = classFile.readUnsignedShort();
    }

    @Override
    protected void writeInfo(DataOutputStream dos) throws IOException
    {
        dos.writeShort(classIndex);
        dos.writeShort(methodIndex);
    }

    @Override
    public void updateLength()
    {
        this.length = 4;
    }

    @Override
    public String toString()
    {
        String className = resolveClassName(classIndex);
        String methodName = methodIndex == 0 ? "None" : resolveMethodName(methodIndex);
        return "EnclosingMethodAttribute{" +
                "className='" + className + '\'' +
                ", methodName='" + methodName + '\'' +
                '}';
    }

    private String resolveClassName(int classInfoIndex)
    {
        Item<?> classRefItem = getClassFile().getConstPool().getItem(classInfoIndex);
        if (classRefItem instanceof ClassRefItem)
        {
            int nameIndex = ((ClassRefItem) classRefItem).getValue();
            Item<?> utf8Item = getClassFile().getConstPool().getItem(nameIndex);
            if (utf8Item instanceof Utf8Item)
            {
                return ((Utf8Item) utf8Item).getValue().replace('/', '.');
            }
        }
        return "Unknown";
    }

    private String resolveMethodName(int methodIndex)
    {
        Item<?> methodRefItem = getClassFile().getConstPool().getItem(methodIndex);
        if (methodRefItem instanceof MethodRefItem)
        {
            MethodRefItem methodRef = (MethodRefItem) methodRefItem;
            Item<?> nameAndTypeItem = getClassFile().getConstPool().getItem(methodRef.getValue().getNameAndTypeIndex());
            if (nameAndTypeItem instanceof NameAndTypeRefItem)
            {
                NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) nameAndTypeItem;
                Item<?> nameItem = getClassFile().getConstPool().getItem(nameAndType.getValue().getNameIndex());
                if (nameItem instanceof Utf8Item)
                {
                    return ((Utf8Item) nameItem).getValue();
                }
            }
        }
        return "Unknown";
    }
}
