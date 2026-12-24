package com.tonic.yabr.util;

/**
 * Internal names, descriptors and method names for the JDK types the toolchain
 * refers to most.
 */
public final class CommonTypes
{

    private CommonTypes() {}

    public static final String OBJECT = "java/lang/Object";
    public static final String STRING = "java/lang/String";
    public static final String CLASS = "java/lang/Class";
    public static final String THROWABLE = "java/lang/Throwable";
    public static final String EXCEPTION = "java/lang/Exception";
    public static final String RUNTIME_EXCEPTION = "java/lang/RuntimeException";
    public static final String ERROR = "java/lang/Error";

    public static final String INTEGER = "java/lang/Integer";
    public static final String LONG = "java/lang/Long";
    public static final String FLOAT = "java/lang/Float";
    public static final String DOUBLE = "java/lang/Double";
    public static final String BOOLEAN = "java/lang/Boolean";
    public static final String BYTE = "java/lang/Byte";
    public static final String SHORT = "java/lang/Short";
    public static final String CHARACTER = "java/lang/Character";
    public static final String NUMBER = "java/lang/Number";

    public static final String STRING_BUILDER = "java/lang/StringBuilder";
    public static final String STRING_BUFFER = "java/lang/StringBuffer";
    public static final String ABSTRACT_STRING_BUILDER = "java/lang/AbstractStringBuilder";

    public static final String ARRAY_LIST = "java/util/ArrayList";
    public static final String HASH_MAP = "java/util/HashMap";
    public static final String HASH_SET = "java/util/HashSet";
    public static final String LINKED_LIST = "java/util/LinkedList";
    public static final String TREE_MAP = "java/util/TreeMap";
    public static final String LINKED_HASH_MAP = "java/util/LinkedHashMap";

    public static final String THREAD = "java/lang/Thread";
    public static final String SYSTEM = "java/lang/System";
    public static final String MATH = "java/lang/Math";
    public static final String ARRAYS = "java/util/Arrays";

    public static final String NULL_POINTER_EXCEPTION = "java/lang/NullPointerException";
    public static final String ARRAY_INDEX_OUT_OF_BOUNDS = "java/lang/ArrayIndexOutOfBoundsException";
    public static final String INDEX_OUT_OF_BOUNDS = "java/lang/IndexOutOfBoundsException";
    public static final String ILLEGAL_ARGUMENT_EXCEPTION = "java/lang/IllegalArgumentException";
    public static final String ILLEGAL_STATE_EXCEPTION = "java/lang/IllegalStateException";
    public static final String CLASS_CAST_EXCEPTION = "java/lang/ClassCastException";
    public static final String ARITHMETIC_EXCEPTION = "java/lang/ArithmeticException";
    public static final String NEGATIVE_ARRAY_SIZE = "java/lang/NegativeArraySizeException";
    public static final String UNSUPPORTED_OPERATION = "java/lang/UnsupportedOperationException";

    public static final String METHOD_HANDLE = "java/lang/invoke/MethodHandle";
    public static final String METHOD_TYPE = "java/lang/invoke/MethodType";
    public static final String CALL_SITE = "java/lang/invoke/CallSite";

    public static final String OBJECT_DESC = "Ljava/lang/Object;";
    public static final String STRING_DESC = "Ljava/lang/String;";
    public static final String CLASS_DESC = "Ljava/lang/Class;";
    public static final String THROWABLE_DESC = "Ljava/lang/Throwable;";

    public static final String OBJECT_ARRAY_DESC = "[Ljava/lang/Object;";
    public static final String STRING_ARRAY_DESC = "[Ljava/lang/String;";
    public static final String BYTE_ARRAY_DESC = "[B";
    public static final String CHAR_ARRAY_DESC = "[C";
    public static final String INT_ARRAY_DESC = "[I";

    public static final String INIT = "<init>";
    public static final String CLINIT = "<clinit>";
    public static final String VOID_NO_ARGS = "()V";
}
