package com.tonic.yabr.renamer;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.StringRefItem;
import com.tonic.yabr.parser.constpool.Utf8Item;
import com.tonic.yabr.testutil.TestUtils;
import com.tonic.yabr.util.AccessBuilder;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for the class-rename Utf8 sharing bug. Constant pools deduplicate Utf8 entries, so a
 * {@code CONSTANT_Class} name and an equal {@code CONSTANT_String} literal can reference the same
 * {@code Utf8Item}. Renaming the class must repoint the class reference to a fresh Utf8 rather than
 * mutating the shared one in place, otherwise the string literal is silently corrupted.
 */
class RenamerSharedUtf8Test
{

    @Test
    void renamingClassPreservesEqualStringConstant() throws IOException
    {
        ClassPool pool = TestUtils.emptyPool();
        int access = new AccessBuilder().setPublic().build();

        // The class that will be renamed.
        pool.createNewClass("com/test/Es", access);

        // A user class that both references com/test/Es AND holds the equal string literal "com/test/Es".
        // findOrAddClass and findOrAddString both go through findOrAddUtf8, so they share one Utf8 entry.
        ClassFile user = pool.createNewClass("com/test/User", access);
        ConstPool cp = user.getConstPool();
        cp.findOrAddClass("com/test/Es");
        cp.findOrAddString("com/test/Es");

        Renamer renamer = new Renamer(pool);
        renamer.mapClass("com/test/Es", "com/test/Renamed");
        renamer.applyUnsafe();

        assertTrue(hasStringConstant(cp, "com/test/Es"),
                "string constant \"com/test/Es\" was corrupted by the class rename");
        assertFalse(hasStringConstant(cp, "com/test/Renamed"),
                "string constant must not have been rewritten to the new class name");
    }

    @Test
    void renamingMethodPreservesEqualStringConstant() throws IOException
    {
        ClassPool pool = TestUtils.emptyPool();
        int access = new AccessBuilder().setPublic().build();

        // Owner declares a method named "es"; Caller both calls it (creating a NameAndType "es")
        // and holds the equal string literal "es" - sharing one Utf8 entry.
        ClassFile owner = pool.createNewClass("com/test/Owner", access);
        owner.createNewMethodWithDescriptor(access, "es", "()V");

        ClassFile caller = pool.createNewClass("com/test/Caller", access);
        ConstPool cp = caller.getConstPool();
        cp.findOrAddMethodRef("com/test/Owner", "es", "()V");
        cp.findOrAddString("es");

        Renamer renamer = new Renamer(pool);
        renamer.mapMethod("com/test/Owner", "es", "()V", "renamed");
        renamer.applyUnsafe();

        assertTrue(hasStringConstant(cp, "es"),
                "string constant \"es\" was corrupted by the method rename (shared NameAndType name Utf8)");
        assertFalse(hasStringConstant(cp, "renamed"),
                "string constant must not have been rewritten to the new method name");
    }

    private static boolean hasStringConstant(ConstPool cp, String value)
    {
        for (Item<?> item : cp.getItems())
        {
            if (item instanceof StringRefItem)
            {
                Item<?> utf8 = cp.getItem(((StringRefItem) item).getValue());
                if (utf8 instanceof Utf8Item && value.equals(((Utf8Item) utf8).getValue()))
                {
                    return true;
                }
            }
        }
        return false;
    }
}
