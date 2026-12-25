package com.tonic.yabr.builder;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.Attribute;
import com.tonic.yabr.parser.attribute.RuntimeVisibleAnnotationsAttribute;
import com.tonic.yabr.parser.attribute.RuntimeVisibleParameterAnnotationsAttribute;
import com.tonic.yabr.parser.attribute.annotation.Annotation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * Shared materialization/attachment helpers for {@link AnnotationBuilder}.
 */
final class AnnotationSupport
{

    private AnnotationSupport()
    {
    }

    static void appendAnnotation(MemberEntry member, ConstPool pool, Annotation annotation, boolean visible)
    {
        String name = attributeName(visible);
        append(member.getAttributes(), pool, annotation, visible,
                nameIndex -> new RuntimeVisibleAnnotationsAttribute(name, member, visible, nameIndex, 0));
    }

    static void appendAnnotation(ClassFile classFile, ConstPool pool, Annotation annotation, boolean visible)
    {
        String name = attributeName(visible);
        append(classFile.getClassAttributes(), pool, annotation, visible,
                nameIndex -> new RuntimeVisibleAnnotationsAttribute(name, classFile, visible, nameIndex, 0));
    }

    /**
     * Emits a parameter-annotations attribute on a freshly-built method.
     */
    static void setParameterAnnotations(MethodEntry method, ConstPool pool, Map<Integer, List<Annotation>> byIndex, int paramCount, boolean visible)
    {
        List<List<Annotation>> parameters = new ArrayList<>(paramCount);
        for (int i = 0; i < paramCount; i++)
        {
            List<Annotation> annotations = byIndex.get(i);
            parameters.add(annotations != null ? annotations : new ArrayList<>());
        }

        String name = visible ? "RuntimeVisibleParameterAnnotations" : "RuntimeInvisibleParameterAnnotations";
        int nameIndex = pool.utf8Index(name);
        RuntimeVisibleParameterAnnotationsAttribute attribute =
                new RuntimeVisibleParameterAnnotationsAttribute(name, method, visible, nameIndex, 0);
        attribute.setParameterAnnotations(parameters);
        attribute.updateLength();
        method.getAttributes().add(attribute);
    }

    private static void append(List<Attribute> attributes, ConstPool pool, Annotation annotation, boolean visible, IntFunction<RuntimeVisibleAnnotationsAttribute> create)
    {
        for (Attribute attribute : attributes)
        {
            if (attribute instanceof RuntimeVisibleAnnotationsAttribute)
            {
                RuntimeVisibleAnnotationsAttribute existing = (RuntimeVisibleAnnotationsAttribute) attribute;
                if (existing.isVisible() == visible)
                {
                    if (existing.getAnnotations() == null)
                    {
                        existing.setAnnotations(new ArrayList<>());
                    }
                    existing.getAnnotations().add(annotation);
                    return;
                }
            }
        }

        int nameIndex = pool.utf8Index(attributeName(visible));
        RuntimeVisibleAnnotationsAttribute created = create.apply(nameIndex);
        List<Annotation> annotations = new ArrayList<>();
        annotations.add(annotation);
        created.setAnnotations(annotations);
        created.updateLength();
        attributes.add(created);
    }

    private static String attributeName(boolean visible)
    {
        return visible ? "RuntimeVisibleAnnotations" : "RuntimeInvisibleAnnotations";
    }
}
