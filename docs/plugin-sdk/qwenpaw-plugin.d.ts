export interface QwenPawPluginContext {
  pluginId: string;
  pageId: string;
  dark: boolean;
  chatFontScale: number;
  locale: string;
  appVersion: string;
}

export interface QwenPawCodePayload {
  type: "code";
  text: string;
  language: string;
  messageId?: string | null;
}

export interface QwenPawAttachmentPayload {
  type: "attachment";
  url: string;
  mime: string;
  fileName: string;
  sizeBytes: number;
  text?: string | null;
}

export type QwenPawPayload = QwenPawCodePayload | QwenPawAttachmentPayload;

export interface QwenPawBridgeItem {
  plugin_id: string;
  scope: string;
  size: number;
  etag: string;
  updated_at: string;
}

export interface QwenPawBridgeRelaySession {
  service: string;
  /** 带一次性 ticket 的 ws:// 或 wss:// 地址，60 秒内有效。 */
  url: string;
  expiresIn: number;
}

export interface QwenPawBridgeList {
  version: number;
  items: QwenPawBridgeItem[];
}

export interface QwenPawBridgeGetResult {
  etag: string;
  /** Base64 编码的插件数据。 */
  data: string;
}

export interface QwenPawBridgePutResult extends QwenPawBridgeItem {}

export interface QwenPawResponse {
  status: number;
  /** Base64 编码的响应正文。 */
  body: string;
  contentType: string;
}

export interface QwenPawPluginApi {
  getContext(): QwenPawPluginContext;
  getPayload(): QwenPawPayload | null;

  /** 返回插件写入时的 JSON 字符串；不存在返回 null。 */
  storageGet(key: string): string | null;
  storageSet(key: string, value: unknown): boolean;
  storageRemove(key: string): boolean;

  request(
    method: "GET" | "POST" | "PUT" | "PATCH" | "DELETE",
    url: string,
    headers?: Record<string, string> | null,
    body?: string | Record<string, unknown> | null,
  ): Promise<QwenPawResponse>;

  bridge: {
    list(): Promise<QwenPawBridgeList>;
    get(pluginId: string, scope?: "global" | "agent"): Promise<QwenPawBridgeGetResult>;
    put(
      pluginId: string,
      scope: "global" | "agent" | undefined,
      base64: string,
      ifMatch?: string | null,
    ): Promise<QwenPawBridgePutResult>;
    delete(pluginId: string, scope?: "global" | "agent"): Promise<Record<string, never>>;
    /**
     * 取一次性 ticket 并返回 Bridge TCP 中继的 WebSocket 地址。
     *
     * 需要 `qwenpawApi` 权限；Bridge 未安装、未配置该服务或访问策略不放行时抛错。
     */
    relaySession(service: string): Promise<QwenPawBridgeRelaySession>;
  };

  copyText(text: string): Promise<boolean>;
  openPage(pluginId: string, pageId: string): void;
  close(): void;
  setTitle(title: string): void;
  toast(message: string): void;
  log(level: "debug" | "info" | "warn" | "error", message: string): void;
}

declare global {
  interface Window {
    QwenPawPlugin: QwenPawPluginApi;
  }
}

export {};
