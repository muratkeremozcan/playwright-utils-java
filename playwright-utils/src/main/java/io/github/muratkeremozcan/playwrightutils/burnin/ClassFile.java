package io.github.muratkeremozcan.playwrightutils.burnin;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What the analysis needs from one compiled class. Names use slashes, as in the class file.
 *
 * @param name the class name
 * @param sourcePath the source file below its source folder, such as {@code com/acme/Movie.java}
 * @param isAbstract whether it is an abstract class or an interface
 * @param declaresConstants whether other classes can hold copies of its constants
 * @param supertypes the superclass and the interfaces
 * @param references names of the classes it refers to; text that only looks like a name can appear
 * @param texts every text in the constant pool, string literals and annotation values included
 */
record ClassFile(
    String name,
    String sourcePath,
    boolean isAbstract,
    boolean declaresConstants,
    Set<String> supertypes,
    Set<String> references,
    List<String> texts) {

  private static final int MAGIC = 0xCAFEBABE;
  private static final int ACC_PRIVATE = 0x0002;
  private static final int ACC_STATIC = 0x0008;
  private static final int ACC_ABSTRACT = 0x0400;

  private static final String SOURCE_FILE = "SourceFile";

  /** A class name inside a descriptor or a generic signature. */
  private static final Pattern DESCRIPTOR = Pattern.compile("L([^\\s.;<:()\\[]+)[;<]");

  static ClassFile read(Path file) throws IOException {
    try (var input = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
      return read(input);
    } catch (IOException | IndexOutOfBoundsException e) {
      throw new IOException("Could not read the class file " + file, e);
    }
  }

  private static ClassFile read(DataInputStream input) throws IOException {
    if (input.readInt() != MAGIC) {
      throw new IOException("Not a class file");
    }
    input.skipNBytes(4); // version
    var pool = ConstantPool.read(input);

    final var access = input.readUnsignedShort();
    final var name = pool.className(input.readUnsignedShort());
    final var supertypes = readSupertypes(input, pool);
    final var declaresConstants = skipMembers(input, pool);
    skipMembers(input, pool); // methods
    var sourceFile = readSourceFile(input, pool);

    return new ClassFile(
        name,
        sourcePath(name, sourceFile),
        (access & ACC_ABSTRACT) != 0,
        declaresConstants,
        supertypes,
        pool.references(),
        pool.texts());
  }

  private static Set<String> readSupertypes(DataInputStream input, ConstantPool pool)
      throws IOException {
    var supertypes = new HashSet<String>();
    supertypes.add(pool.className(input.readUnsignedShort()));
    var interfaces = input.readUnsignedShort();
    for (var i = 0; i < interfaces; i++) {
      supertypes.add(pool.className(input.readUnsignedShort()));
    }
    return supertypes;
  }

  /** Returns whether a member is a constant that the compiler copies into other classes. */
  private static boolean skipMembers(DataInputStream input, ConstantPool pool) throws IOException {
    var hasConstant = false;
    var members = input.readUnsignedShort();
    for (var i = 0; i < members; i++) {
      var access = input.readUnsignedShort();
      input.skipNBytes(4); // name and descriptor
      var visibleStatic = (access & ACC_STATIC) != 0 && (access & ACC_PRIVATE) == 0;
      var attributes = input.readUnsignedShort();
      for (var j = 0; j < attributes; j++) {
        var attribute = pool.text(input.readUnsignedShort());
        input.skipNBytes(Integer.toUnsignedLong(input.readInt()));
        hasConstant |= visibleStatic && "ConstantValue".equals(attribute);
      }
    }
    return hasConstant;
  }

  /** Returns an empty text for a class compiled without debug information. */
  private static String readSourceFile(DataInputStream input, ConstantPool pool)
      throws IOException {
    var sourceFile = "";
    var attributes = input.readUnsignedShort();
    for (var i = 0; i < attributes; i++) {
      var attribute = pool.text(input.readUnsignedShort());
      var length = Integer.toUnsignedLong(input.readInt());
      if (SOURCE_FILE.equals(attribute)) {
        sourceFile = pool.text(input.readUnsignedShort());
      } else {
        input.skipNBytes(length);
      }
    }
    return sourceFile;
  }

  private static String sourcePath(String name, String sourceFile) {
    var nameStart = name.lastIndexOf('/') + 1;
    if (!sourceFile.isEmpty()) {
      return name.substring(0, nameStart) + sourceFile;
    }
    var nested = name.indexOf('$', nameStart + 1);
    return (nested < 0 ? name : name.substring(0, nested)) + ".java";
  }

  /** The texts of a constant pool by index, and for each class entry the index of its name. */
  private record ConstantPool(String[] entries, int[] classNames) {

    static ConstantPool read(DataInputStream input) throws IOException {
      var size = input.readUnsignedShort();
      var pool = new ConstantPool(new String[size], new int[size]);
      var index = 1;
      while (index < size) {
        index += pool.readEntry(input, index);
      }
      return pool;
    }

    /** Returns how many indexes the entry takes. */
    private int readEntry(DataInputStream input, int index) throws IOException {
      var tag = input.readUnsignedByte();
      switch (tag) {
        case 1 -> entries[index] = input.readUTF();
        case 7 -> classNames[index] = input.readUnsignedShort();
        case 8, 16, 19, 20 -> input.skipNBytes(2); // string, method type, module, package
        case 15 -> input.skipNBytes(3); // method handle
        case 3, 4, 9, 10, 11, 12, 17, 18 -> input.skipNBytes(4); // numbers and member references
        case 5, 6 -> input.skipNBytes(8); // long and double
        default -> throw new IOException("Unknown constant pool tag " + tag);
      }
      return tag == 5 || tag == 6 ? 2 : 1;
    }

    /** Returns an empty text when there is none, such as the superclass of a module. */
    String text(int index) {
      return Objects.requireNonNullElse(entries[index], "");
    }

    String className(int index) {
      return text(classNames[index]);
    }

    List<String> texts() {
      var texts = new ArrayList<String>();
      for (var entry : entries) {
        if (entry != null) {
          texts.add(entry);
        }
      }
      return texts;
    }

    Set<String> references() {
      var references = new HashSet<String>();
      for (var classIndex = 0; classIndex < classNames.length; classIndex++) {
        references.add(className(classIndex));
      }
      for (var text : texts()) {
        DESCRIPTOR.matcher(text).results().forEach(match -> references.add(match.group(1)));
        // A string can name a class, optionally with a method, as JUnit's @MethodSource does.
        var method = text.indexOf('#');
        references.add((method < 0 ? text : text.substring(0, method)).replace('.', '/'));
      }
      return references;
    }
  }
}
