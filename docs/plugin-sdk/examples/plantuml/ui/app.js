// PlantUML 示例插件：演示 payload、host.fetch、clipboard 与主题变量。
//
// 这个文件不经过构建，只能使用浏览器原生能力；宿主 API 挂在
// window.QwenPawPlugin 上，具体签名见 docs/plugin-sdk/qwenpaw-plugin.d.ts。

const host = window.QwenPawPlugin;
const source = document.getElementById("source");
const status = document.getElementById("status");
const preview = document.getElementById("preview");
const renderButton = document.getElementById("render");
const copyButton = document.getElementById("copy");

const PROXY_KEY = "plantuml.server";
const DEFAULT_SERVER = "https://www.plantuml.com/plantuml/svg/";

function setStatus(text) {
  status.textContent = text || "";
}

function decodeBase64(base64) {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

// PlantUML 的 URL 格式是 deflate 压缩后再用其自定义字母表的 Base64 编码。
const PLANTUML_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-_";

function encode6bit(value) {
  return PLANTUML_ALPHABET[value & 0x3f];
}

function append3bytes(b1, b2, b3) {
  return (
    encode6bit(b1 >> 2) +
    encode6bit(((b1 & 0x3) << 4) | (b2 >> 4)) +
    encode6bit(((b2 & 0xf) << 2) | (b3 >> 6)) +
    encode6bit(b3 & 0x3f)
  );
}

async function encodeDiagram(text) {
  if (!("CompressionStream" in window)) throw new Error("当前 WebView 不支持压缩");
  const stream = new CompressionStream("deflate-raw");
  const writer = stream.writable.getWriter();
  writer.write(new TextEncoder().encode(text));
  writer.close();
  const bytes = new Uint8Array(await new Response(stream.readable).arrayBuffer());
  let encoded = "";
  for (let i = 0; i < bytes.length; i += 3) {
    if (i + 2 === bytes.length) encoded += append3bytes(bytes[i], bytes[i + 1], 0);
    else if (i + 1 === bytes.length) encoded += append3bytes(bytes[i], 0, 0);
    else encoded += append3bytes(bytes[i], bytes[i + 1], bytes[i + 2]);
  }
  return encoded;
}

async function loadServer() {
  try {
    const raw = host.storageGet(PROXY_KEY);
    return raw ? JSON.parse(raw) : DEFAULT_SERVER;
  } catch {
    return DEFAULT_SERVER;
  }
}

async function render() {
  const text = source.value.trim();
  if (!text) return;
  setStatus("正在渲染…");
  preview.replaceChildren();
  try {
    const server = await loadServer();
    const url = server + await encodeDiagram(text);
    const result = await host.request("GET", url, null, null);
    if (result.error) throw new Error(result.error);
    if (result.status >= 400) throw new Error(`HTTP ${result.status}`);
    const bytes = decodeBase64(result.body);
    const blob = new Blob([bytes], { type: result.contentType || "image/svg+xml" });
    const img = document.createElement("img");
    img.alt = "PlantUML 图表";
    img.src = URL.createObjectURL(blob);
    preview.replaceChildren(img);
    setStatus("");
  } catch (error) {
    setStatus(`渲染失败：${error.message || error}`);
  }
}

renderButton.addEventListener("click", render);
copyButton.addEventListener("click", async () => {
  const ok = await host.copyText(source.value);
  setStatus(ok ? "已复制" : "复制失败");
});

window.addEventListener("qwenpaw:payload", (event) => {
  const payload = event.detail;
  if (payload && payload.type === "code" && payload.text) {
    source.value = payload.text;
    render();
  }
});

(async () => {
  const payload = host.getPayload();
  if (payload && payload.type === "code" && payload.text) {
    source.value = payload.text;
    render();
  }
})();
