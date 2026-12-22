// Apply the existing H5 terrain shader to Noosa's own canvas only.
(function () {
    if (window.lowQuality) return;
    const canvas = document.getElementById('canvas');
    const create = canvas.getContext.bind(canvas);
    canvas.getContext = function(type, options) {
        const gl = create(type, options);
        if (gl && type.includes('webgl')) {
            canvas.getContext = create;
            install(gl);
        }
        return gl;
    };
    function install(gl) {
    const lighting = true, motion = !matchMedia('(prefers-reduced-motion: reduce)').matches;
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

    const bind = gl.bindTexture.bind(gl), activate = gl.activeTexture.bind(gl);
    const use = gl.useProgram.bind(gl), link = gl.linkProgram.bind(gl), source = gl.shaderSource.bind(gl);
    let unit = gl.TEXTURE0;
    gl.activeTexture = function(value) { unit = value; activate(value); };
    gl.bindTexture = function(target, value) {
        bind(target,value);
        if (unit === gl.TEXTURE0 && target === gl.TEXTURE_2D) {
            texture = value;
            applyLight();
        }
    };
    gl.shaderSource = (shader, text) => source(shader, shaderSource(text));
    gl.linkProgram = function(p) {
        link(p);
        const lamp = gl.getUniformLocation(p, 'uLamp');
        if (lamp) {
            lamps.set(p, {lamp, pulse:gl.getUniformLocation(p,'uPulse'), material:gl.getUniformLocation(p,'uMaterial')});
            samplers.set(p, gl.getUniformLocation(p,'uRelief'));
        }
    };
    gl.useProgram = function(p) { use(p); program = p; applyLight(); };
    window.dungeonLight = {
        mark(type) { if (texture) terrain.set(texture, type); applyLight(); },
        upload:uploadRelief,
        lamp(x,y,w,h,torch) {
            lamp[0]=x; lamp[1]=y; lamp[2]=w; lamp[3]=h; carried= torch;
            if (w) updatePulse();
            lastLamp = null;
            applyLight();
        }
    };
    }
})();
