package h5;

import com.badlogic.gdx.graphics.GL20;
import java.io.*;
import java.lang.reflect.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

// A frame is a little-endian, 4-byte aligned list of commands for web/renderer.js.
// Persistent handles are created here; their WebGL objects live only in the browser.
final class WebGL implements InvocationHandler {
    private ByteBuffer frame = ByteBuffer.allocate(1024 * 1024).order(ByteOrder.LITTLE_ENDIAN);
    private int nextId = 1;

    GL20 create() {
        return (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(), new Class<?>[]{GL20.class}, this);
    }

    void send(DataOutputStream stream) throws IOException {
        stream.writeInt(frame.position());
        stream.write(frame.array(), 0, frame.position());
        stream.flush();
        frame.clear();
    }

    private void reserve(int size) {
        if (frame.remaining() < size) {
            var larger = ByteBuffer.allocate(Math.max(frame.capacity()*2, frame.position()+size))
                    .order(ByteOrder.LITTLE_ENDIAN);
            larger.put(frame.flip());
            frame = larger;
        }
    }

    void command(int code, Object... args) {
        reserve(128);
        frame.putInt(code);
        for (Object arg : args) {
            if (arg instanceof Integer i) frame.putInt(i);
            else if (arg instanceof Float f) frame.putFloat(f);
            else if (arg instanceof Boolean b) frame.putInt(b ? 1 : 0);
            else if (arg instanceof byte[] pixels) {
                reserve(pixels.length + 128);
                frame.putInt(pixels.length).put(pixels);
                align();
            } else if (arg instanceof String s) {
                byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
                reserve(bytes.length + 128);
                frame.putInt(bytes.length).put(bytes);
                align();
            } else throw new IllegalArgumentException("Unexpected WebGL argument " + arg);
        }
    }

    private void align() {
        while (frame.position() % 4 != 0) frame.put((byte)0);
    }

    private void data(Buffer source, int bytes) {
        reserve(bytes + 8);
        frame.putInt(bytes);
        if (source instanceof ByteBuffer b) frame.put(b.duplicate().limit(b.position()+bytes));
        else {
            if (source instanceof FloatBuffer f) frame.asFloatBuffer().put(f.duplicate().limit(f.position()+bytes/4));
            else if (source instanceof ShortBuffer s) frame.asShortBuffer().put(s.duplicate().limit(s.position()+bytes/2));
            else if (source instanceof IntBuffer i) frame.asIntBuffer().put(i.duplicate().limit(i.position()+bytes/4));
            else throw new IllegalArgumentException("Unsupported buffer " + source);
            frame.position(frame.position()+bytes);
        }
        align();
    }

    @Override public Object invoke(Object proxy, Method method, Object[] a) {
        switch (method.getName()) {
            case "glGenTexture": command(1, nextId); return nextId++;
            case "glBindTexture": command(2, a); break;
            case "glDeleteTexture": command(3, a); break;
            case "glActiveTexture": command(4, a); break;
            case "glTexParameterf": command(5, a); break;
            case "glTexParameteri": command(5, a[0], a[1], ((Number)a[2]).floatValue()); break;
            case "glPixelStorei": command(6, a); break;
            case "glTexImage2D":
            case "glTexSubImage2D":
                command(method.getName().equals("glTexImage2D") ? 7 : 8,
                        a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7]);
                Buffer pixels = (Buffer)a[8];
                if (pixels == null) frame.putInt(0);
                else data(pixels, pixels.remaining() * (pixels instanceof IntBuffer ? 4 : 1));
                break;
            case "glGenBuffer": command(9, nextId); return nextId++;
            case "glBindBuffer": command(10, a); break;
            case "glDeleteBuffer": command(11, a); break;
            case "glBufferData":
                command(12, a[0], a[3]);
                data((Buffer)a[2], (int)a[1]);
                break;
            case "glBufferSubData":
                command(13, a[0], a[1]);
                data((Buffer)a[3], (int)a[2]);
                break;
            case "glCreateShader": command(14, nextId, a[0]); return nextId++;
            case "glShaderSource": command(15, a); break;
            case "glCompileShader": command(16, a); break;
            case "glDeleteShader": command(17, a); break;
            case "glCreateProgram": command(18, nextId); return nextId++;
            case "glAttachShader": command(19, a); break;
            case "glLinkProgram": command(20, a); break;
            case "glDeleteProgram": command(21, a); break;
            case "glUseProgram": command(22, a); break;
            // Compile and link are checked when the browser executes this batch.
            case "glGetShaderiv":
            case "glGetProgramiv": ((IntBuffer)a[2]).put(0, 1); break;
            case "glGetAttribLocation":
                return switch ((String)a[1]) {
                    case "aXYZW" -> 0;
                    case "aUV" -> 1;
                    default -> throw new IllegalArgumentException("Unknown attribute " + a[1]);
                };
            case "glGetUniformLocation": command(23, nextId, a[0], a[1]); return nextId++;
            case "glUniform1f": command(24, a); break;
            case "glUniform2f": command(25, a); break;
            case "glUniform4f": command(26, a); break;
            case "glUniformMatrix4fv":
                command(27, a[0]);
                frame.asFloatBuffer().put((float[])a[3], (int)a[4], 16);
                frame.position(frame.position()+64);
                break;
            case "glEnableVertexAttribArray": command(28, a); break;
            case "glDisableVertexAttribArray": command(29, a); break;
            case "glVertexAttribPointer":
                // Noosa uses interleaved XY/UV. WebGL requires a VBO even for client arrays.
                if (a[5] instanceof FloatBuffer v) {
                    if ((int)a[0] == 0) {
                        command(30);
                        data(v, v.remaining()*4);
                    }
                    command(31, a[0],a[1],a[2],a[3],a[4],v.position()*4);
                } else command(31, a);
                break;
            case "glDrawElements":
                if (a[3] instanceof ShortBuffer indices) {
                    command(32);
                    data(indices, (int)a[1]*2);
                    command(33, a[0],a[1],a[2],0);
                } else command(33, a);
                break;
            case "glEnable": command(34, a); break;
            case "glDisable": command(35, a); break;
            case "glBlendFunc": command(36, a); break;
            case "glScissor": command(37, a); break;
            case "glClear": command(38, a); break;
            case "glGenerateMipmap": command(39, a); break;
            case "glGetError": return GL20.GL_NO_ERROR;
            case "toString": return "H5 WebGL";
            default: throw new UnsupportedOperationException(method.toString());
        }
        return null;
    }
}
