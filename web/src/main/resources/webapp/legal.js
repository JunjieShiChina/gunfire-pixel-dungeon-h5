(() => {
    "use strict";
    // The packager embeds the texts so this screen also works offline, without a web redirect.
    const data = /* LEGAL_DATA */ {};
    const source = "https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/h5-20261222-community";
    window.openGunfireNotices = () => {
        if (document.getElementById("gunfire-legal")) return;
        const canvas = document.getElementById("canvas");
        const dialog = document.createElement("section");
        dialog.id = "gunfire-legal";
        dialog.setAttribute("role", "dialog");
        dialog.setAttribute("aria-modal", "true");
        dialog.setAttribute("aria-label", "原作者与开源许可");
        dialog.innerHTML = `<style>
          #gunfire-legal {position:fixed;z-index:9999;display:grid;place-items:center;background:#050711e8;
            color:#f3eee1;font:15px/1.6 "Microsoft YaHei",sans-serif;touch-action:pan-y;box-sizing:border-box;padding:8px}
          #gunfire-legal article {display:flex;flex-direction:column;max-height:100%;width:min(100%,680px);
            min-height:0;background:#111c30;border:2px solid #d99a54;box-sizing:border-box;overflow:hidden}
          #gunfire-legal header,#gunfire-legal nav {display:flex;align-items:center;gap:4px;padding:5px 8px;flex:none}
          #gunfire-legal strong {flex:1;color:#ffdc89;font-size:16px}
          #gunfire-legal button {font:inherit;font-size:14px;min-height:40px;color:#fff;border:1px solid #627798;
            background:#20344f;padding:4px 8px;cursor:pointer;border-radius:4px}
          #gunfire-legal nav button {flex:1}
          #gunfire-legal button[aria-pressed=true] {background:#714029;color:#ffe4ab;border-color:#ffbf6c}
          #gunfire-legal main {min-height:0;overflow:auto;overscroll-behavior:contain;touch-action:pan-y;
            padding:12px 16px 18px;white-space:pre-wrap;overflow-wrap:anywhere;user-select:text;
            -webkit-user-select:text;border-top:1px solid #40536a}
        </style><article><header><strong>原作者与开源许可</strong><button type="button">关闭</button></header>
          <nav><button type="button">署名</button><button type="button">GPLv3</button><button type="button">获取源码</button></nav>
          <main tabindex="0"></main></article>`;
        const body = dialog.querySelector("main");
        const close = dialog.querySelector("button");
        const buttons = [...dialog.querySelectorAll("nav button")];
        const texts = [
            data.credits,
            data.license,
            "本版本对应源码（可选择复制）\n" + source +
            "\n\n此前上线的 TapTap 916586\nhttps://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/taptap-916586" +
            "\n\n仓库内可免费下载完整源码、构建脚本和美术源文件。构建步骤见 README.md。\n\n" + data.notice
        ];
        function select(index) {
            body.textContent = texts[index] || source;
            body.scrollTop = 0;
            buttons.forEach((b, i) => b.setAttribute("aria-pressed", String(i === index)));
        }
        function layout() {
            const box = canvas.getBoundingClientRect();
            Object.assign(dialog.style, {left:box.left+"px",top:box.top+"px",width:box.width+"px",height:box.height+"px",
                gridTemplateRows:"minmax(0,1fr)",gridTemplateColumns:"minmax(0,1fr)"});
        }
        function dismiss() {
            window.removeEventListener("resize", layout);
            dialog.remove();
            canvas.focus();
        }
        close.onclick = dismiss;
        buttons.forEach((b, i) => b.onclick = () => select(i));
        dialog.addEventListener("keydown", event => {
            if (event.key === "Escape") { event.preventDefault(); dismiss(); }
            if (event.key === "Tab") {
                if (event.shiftKey && document.activeElement === close) { event.preventDefault(); body.focus(); }
                else if (!event.shiftKey && document.activeElement === body) { event.preventDefault(); close.focus(); }
            }
        });
        for (const type of ["keydown","keyup","wheel","pointerdown","pointerup","mousedown","mouseup","touchstart","touchend","touchmove","click"]) {
            dialog.addEventListener(type, event => event.stopPropagation());
        }
        document.body.appendChild(dialog);
        window.addEventListener("resize", layout);
        select(0);
        layout();
        close.focus();
    };
})();
