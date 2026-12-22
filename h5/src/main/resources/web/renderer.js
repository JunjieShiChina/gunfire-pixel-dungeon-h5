// Counterpart to WebGL.java. Every command and blob begins on a 32-bit boundary.
export function renderer(canvas, audio, exit, lighting, motion = true) {
    const gl = canvas.getContext("webgl", {alpha:false, antialias:false, depth:false});
    if (!gl) throw new Error("浏览器未启用 WebGL，请检查硬件加速设置。");
    const objects = new Map([[0, null]]);
    const vertices = gl.createBuffer(), indices = gl.createBuffer();
    const decoder = new TextDecoder();
    const uniforms = new Map();
    // Noosa uses texture unit 0. Reserve unit 1 for the entire level and keep
    // a complete neutral texture bound even while showing the title screen.
    const relief = lighting ? gl.createTexture() : null;
    let reliefWidth = 0, reliefHeight = 0;
    function uploadRelief(w,h,pixels) {
        gl.activeTexture(gl.TEXTURE1);
        gl.bindTexture(gl.TEXTURE_2D, relief);
        if (w === reliefWidth && h === reliefHeight) {
            gl.texSubImage2D(gl.TEXTURE_2D,0,0,0,w,h,gl.RGBA,gl.UNSIGNED_BYTE,pixels);
        } else {
            gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,w,h,0,gl.RGBA,gl.UNSIGNED_BYTE,pixels);
            reliefWidth = w;
            reliefHeight = h;
        }
        gl.activeTexture(gl.TEXTURE0);
    }
    if (lighting) {
        uploadRelief(1,1,new Uint8Array([255,0,0,0]));
        gl.activeTexture(gl.TEXTURE1);
        gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
        gl.activeTexture(gl.TEXTURE0);
    }
    const terrain = new WeakMap(), lamps = new WeakMap(), samplers = new WeakMap();
    let program, texture, lastLamp, lastMaterial, carried = 0;
    const lamp = new Float32Array(4);
    const unlit = new Float32Array(4);
    const pulse = new Float32Array(4);
    function updatePulse() {
        // Compute the two irregular flame rhythms once, independent of the lamp count.
        const t = performance.now() * 0.001;
        pulse[0] = motion ? 0.095*Math.sin(7.7*t)+0.055*Math.sin(15.3*t)+0.045*Math.sin(2.3*t) : 0;
        pulse[1] = motion ? 0.085*Math.sin(9.4*t)+0.060*Math.sin(4.1*t)+0.042*Math.sin(18.7*t) : 0;
        pulse[2] = motion ? (t % 32) * (Math.PI/16) : -1;
        pulse[3] = carried * (0.32 + 0.6*pulse[1]);
    }
    function applyLight() {
        if (!lighting || !program) return;
        if (samplers.has(program)) {
            gl.uniform1i(samplers.get(program), 1);
            samplers.delete(program);
        }
        const uniform = lamps.get(program);
        const material = lamp[2] > 0 ? terrain.get(texture) : undefined;
        if (uniform && (lastLamp !== uniform || lastMaterial !== material)) {
            gl.uniform4fv(uniform.lamp, material !== undefined ? lamp : unlit);
            if (material !== undefined) {
                gl.uniform4fv(uniform.pulse, pulse);
                gl.uniform1f(uniform.material, material);
            }
            lastLamp = uniform;
            lastMaterial = material;
        }
    }
    function shaderSource(source) {
        if (!lighting || !source.includes("varying vec2 vUV;")) return source;
        const vertex = source.includes("gl_Position");
        const decl = "varying mediump vec4 vField;\nuniform mediump vec4 uLamp;\n" +
            (vertex ? "" : "uniform lowp sampler2D uRelief;\nuniform mediump vec4 uPulse;\nuniform mediump float uMaterial;\nmediump vec2 waves = vec2(0.0);\n");
        // The original water is one repeating SkinnedBlock scrolling downstream.
        // Perturb only that surface, never the cutout tiles covering the shoreline.
        if (!vertex) source = source.replace("gl_FragColor = texture2D( uTex, vUV );", `
            vec2 flowUV = vUV;
            if (uLamp.z > 0.0 && uMaterial > 0.5 && uMaterial < 2.5 && uPulse.z >= 0.0) {
                vec2 world = vField.zw + uLamp.xy;
                vec2 bands = vec2(world.y*7.6 + world.x*1.3, world.x*3.4 - world.y*1.9);
                vec2 speed = uMaterial < 1.5 ? vec2(9.0,-6.0) : vec2(3.0,-2.0);
                waves = sin(bands + speed*uPulse.z);
                flowUV += waves * vec2(0.023,0.012) + world.yx * vec2(0.042,-0.024);
            }
            gl_FragColor = texture2D( uTex, flowUV );`);
        const end = source.lastIndexOf("}");
        const body = vertex ? `
            vec2 tile = (uModel * aXYZW).xy * 0.0625;
            vField = vec4(tile * uLamp.zw, tile - uLamp.xy);
        ` : `
            if (uLamp.z > 0.0) {
                vec4 field = texture2D(uRelief, vField.xy);
                vec2 delta = vField.zw;
                float d2 = dot(delta,delta);
                float fade = max(0.0, 1.0 - 0.03125*d2);
                float pool = fade*fade / (1.0 + 0.155*d2);
                float flame = field.g + dot(vec2(field.a,field.g-field.a),uPulse.xy);
                float warmth = pool + flame * (0.89 - 0.39*pool) + uPulse.w*fade*fade;
                bool hot = uMaterial > 1.5;
                float bounceLevel = field.b;
                float glint = 0.0;
                if (bounceLevel > 0.0 && uPulse.z >= 0.0) {
                    if (uMaterial > 0.5 && uMaterial < 2.5) {
                        float crest = max(0.0,dot(waves,vec2(0.62,0.38)));
                        glint = crest*crest;
                        bounceLevel *= 1.0 + waves.y*(hot ? 0.19 : 0.12);
                    } else {
                        vec2 p = vField.zw + uLamp.xy;
                        float wave = sin(dot(p,vec2(3.4,-1.9))-uPulse.z*(hot ? 2.0 : 6.0));
                        bounceLevel *= 1.0 + wave*(hot ? 0.19 : 0.12);
                    }
                }
                vec3 spill = hot ? vec3(0.57,0.16,0.012) : vec3(0.035,0.12,0.145);
                vec3 light = vec3(0.90,0.98,1.075)
                    + vec3(0.78,0.38,0.07) * warmth
                    + spill * bounceLevel;
                vec2 feet = (delta - vec2(0.09,0.18)) * vec2(1.85,4.4);
                float contact = max(0.0,1.0-dot(feet,feet));
                float ao = field.r * (1.0 - 0.42*contact);
                vec3 bounce = vec3(0.055,0.025,0.008) * warmth;
                if (hot) {
                    bounce += vec3(0.115,0.040,0.004)*bounceLevel*(1.0+1.6*glint);
                } else {
                    bounce += bounceLevel*(vec3(0.016,0.044,0.055)*pool
                        + glint*vec3(0.13,0.27,0.30)*(0.52+pool)
                        + glint*flame*vec3(0.52,0.25,0.055));
                }
                gl_FragColor.rgb = (gl_FragColor.rgb * light + gl_FragColor.a * bounce) * ao;
            }
        `;
        return decl + source.slice(0, end) + body + source.slice(end);
    }

    return function render(buffer, width, height) {
        if (canvas.width !== width || canvas.height !== height) {
            canvas.width = width;
            canvas.height = height;
            gl.viewport(0, 0, width, height);
        }
        const ints = new Int32Array(buffer), floats = new Float32Array(buffer);
        let cursor = 0;
        const i = () => ints[cursor++];
        const f = () => floats[cursor++];
        const object = () => objects.get(i());
        const bytes = () => {
            const length = i();
            const data = new Uint8Array(buffer, cursor*4, length);
            cursor += Math.ceil(length/4);
            return data;
        };
        const string = () => decoder.decode(bytes());
        function remove(fn) {
            const id = i();
            fn.call(gl, objects.get(id));
            objects.delete(id);
        }

        while (cursor < ints.length) {
            const op = i();
            switch (op) {
                case 1: objects.set(i(), gl.createTexture()); break;
                case 2: {
                    const target = i();
                    texture = object();
                    gl.bindTexture(target, texture);
                    applyLight();
                    break;
                }
                case 3: remove(gl.deleteTexture); break;
                case 4: gl.activeTexture(i()); break;
                case 5: gl.texParameterf(i(), i(), f()); break;
                case 6: gl.pixelStorei(i(), i()); break;
                case 7:
                case 8: {
                    const args = [i(),i(),i(),i(),i(),i(),i(),i()];
                    const data = bytes();
                    // A space glyph can have an empty bitmap. WebGL rejects a null sub-image.
                    if (op === 8 && (!args[4] || !args[5])) break;
                    const pixels = !data.length ? null : args[7] === gl.UNSIGNED_BYTE ? data :
                        new Uint16Array(buffer, data.byteOffset, data.length/2);
                    if (op === 7) gl.texImage2D(...args, pixels);
                    else gl.texSubImage2D(...args, pixels);
                    break;
                }
                case 9: objects.set(i(), gl.createBuffer()); break;
                case 10: gl.bindBuffer(i(), object()); break;
                case 11: remove(gl.deleteBuffer); break;
                case 12: {
                    const target = i(), usage = i();
                    gl.bufferData(target, bytes(), usage);
                    break;
                }
                case 13: gl.bufferSubData(i(), i(), bytes()); break;
                case 14: objects.set(i(), gl.createShader(i())); break;
                case 15: gl.shaderSource(object(), shaderSource(string())); break;
                case 16: {
                    const shader = object();
                    gl.compileShader(shader);
                    if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS))
                        throw new Error(gl.getShaderInfoLog(shader));
                    break;
                }
                case 17: remove(gl.deleteShader); break;
                case 18: objects.set(i(), gl.createProgram()); break;
                case 19: gl.attachShader(object(), object()); break;
                case 20: {
                    const program = object();
                    gl.bindAttribLocation(program, 0, "aXYZW");
                    gl.bindAttribLocation(program, 1, "aUV");
                    gl.linkProgram(program);
                    if (!gl.getProgramParameter(program, gl.LINK_STATUS))
                        throw new Error(gl.getProgramInfoLog(program));
                    uniforms.set(program, []);
                    if (lighting) {
                        const lamp = gl.getUniformLocation(program,"uLamp");
                        if (lamp) lamps.set(program, {lamp, pulse:gl.getUniformLocation(program,"uPulse"),
                            material:gl.getUniformLocation(program,"uMaterial")});
                        const sampler = gl.getUniformLocation(program,"uRelief");
                        if (sampler) samplers.set(program,sampler);
                    }
                    break;
                }
                case 21: {
                    const program = objects.get(ints[cursor]);
                    for (const id of uniforms.get(program) || []) objects.delete(id);
                    uniforms.delete(program);
                    remove(gl.deleteProgram);
                    break;
                }
                case 22: program = object(); gl.useProgram(program); applyLight(); break;
                case 23: {
                    const id = i(), program = object();
                    objects.set(id, gl.getUniformLocation(program, string()));
                    uniforms.get(program).push(id);
                    break;
                }
                case 24: gl.uniform1f(object(), f()); break;
                case 25: gl.uniform2f(object(), f(), f()); break;
                case 26: gl.uniform4f(object(), f(), f(), f(), f()); break;
                case 27: {
                    const location = object();
                    gl.uniformMatrix4fv(location, false, floats.subarray(cursor, cursor+16));
                    cursor += 16;
                    break;
                }
                case 28: gl.enableVertexAttribArray(i()); break;
                case 29: gl.disableVertexAttribArray(i()); break;
                case 30:
                    gl.bindBuffer(gl.ARRAY_BUFFER, vertices);
                    gl.bufferData(gl.ARRAY_BUFFER, bytes(), gl.STREAM_DRAW);
                    break;
                case 31: gl.vertexAttribPointer(i(), i(), i(), !!i(), i(), i()); break;
                case 32:
                    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, indices);
                    gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, bytes(), gl.STREAM_DRAW);
                    break;
                case 33: gl.drawElements(i(), i(), i(), i()); break;
                case 34: gl.enable(i()); break;
                case 35: gl.disable(i()); break;
                case 36: gl.blendFunc(i(), i()); break;
                case 37: gl.scissor(i(), i(), i(), i()); break;
                case 38: gl.clear(i()); break;
                case 39: gl.generateMipmap(i()); break;
                case 40: audio.effect(string(), f(), f(), f()); break;
                case 41: audio.music(i(), string(), !!i(), f(), !!i()); break;
                case 42: exit(); break;
                case 43: terrain.set(object(), i()); applyLight(); break;
                case 44:
                    lamp.set(floats.subarray(cursor, cursor+4));
                    cursor += 4;
                    carried = f();
                    if (lamp[2] > 0) updatePulse();
                    lastLamp = null;
                    applyLight();
                    break;
                case 45: {
                    const w = i(), h = i(), pixels = bytes();
                    if (lighting) uploadRelief(w,h,pixels);
                    break;
                }
                default: throw new Error("无法解析绘制指令 " + op);
            }
        }
    };
}
