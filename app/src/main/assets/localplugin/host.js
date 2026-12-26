// QP Node 插件宿主 API 的 JS 适配层。
// 原生对象是 window.QwenPawNative；插件只使用这里的 window.QwenPawPlugin。
(function () {
  const native = window.QwenPawNative;
  if (!native || window.QwenPawPlugin) return;

  const pending = new Map();
  let sequence = 0;

  window.__qwenpawResolve = function (id, payload) {
    const entry = pending.get(id);
    if (!entry) return;
    pending.delete(id);
    try {
      const value = JSON.parse(payload);
      if (value && value.error) entry.reject(new Error(value.error));
      else entry.resolve(value);
    } catch (error) {
      entry.reject(error);
    }
  };

  function call(method, ...args) {
    return new Promise((resolve, reject) => {
      const id = `r${++sequence}`;
      pending.set(id, { resolve, reject });
      try {
        native[method](id, ...args);
      } catch (error) {
        pending.delete(id);
        reject(error);
      }
    });
  }

  function encodeBody(body) {
    if (body === null || body === undefined) return null;
    const text = typeof body === "string" ? body : JSON.stringify(body);
    return btoa(unescape(encodeURIComponent(text)));
  }

  window.QwenPawPlugin = {
    getContext: () => JSON.parse(native.getContext() || "{}"),
    getPayload: () => {
      try {
        const raw = native.getPayload();
        return raw && raw !== "null" ? JSON.parse(raw) : null;
      } catch {
        return null;
      }
    },
    storageGet: (key) => {
      const value = native.storageGet(key);
      return value === "null" ? null : value;
    },
    storageSet: (key, value) => native.storageSet(key, JSON.stringify(value)),
    storageRemove: (key) => native.storageRemove(key),
    request: (method, url, headers, body) =>
      call("fetch", url, method, headers ? JSON.stringify(headers) : null, encodeBody(body)),
    bridge: {
      list: () => call("bridgeList"),
      get: (pluginId, scope) => call("bridgeGet", pluginId, scope || "global"),
      put: (pluginId, scope, base64, ifMatch) =>
        call("bridgePut", pluginId, scope || "global", base64, ifMatch || null),
      delete: (pluginId, scope) => call("bridgeDelete", pluginId, scope || "global"),
      relaySession: (service) => call("relaySession", service),
    },
    copyText: (text) => Promise.resolve(native.clipboardWrite(text)),
    openPage: (pluginId, pageId) => native.openPage(pluginId, pageId),
    close: () => native.closePage(),
    setTitle: (title) => native.setTitle(title),
    toast: (message) => native.toast(message),
    log: (level, message) => native.log(level, message),
  };
})();
