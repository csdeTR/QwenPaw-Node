import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vitepress'

const base = '/QwenPaw-Node/'
const repo = 'https://github.com/csdeTR/QwenPaw-Node'
const gitee = 'https://gitee.com/csdetr/QwenPaw-Node'

// VitePress 默认 NFKD 会拆开日文浊音符号，标题 ID 与正文锚点因此不一致
const slugify = (str) => str
  .normalize('NFKD')
  .replace(/[\u0300-\u036F]/g, '')
  .replace(/[\u0000-\u001f]/g, '')
  .replace(/[\s~`!@#$%^&*()\-_+=[\]{}|\\;:"'“”‘’<>,.?/]+/g, '-')
  .replace(/-{2,}/g, '-')
  .replace(/^-+|-+$/g, '')
  .replace(/^(\d)/, '_$1')
  .toLowerCase()
  .normalize('NFC')

// 版本号与 Gradle 配置同源，发版改 versionName 后导航自动跟随
let version = ''
try {
  const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
  const gradle = readFileSync(resolve(root, 'app/build.gradle.kts'), 'utf8')
  version = gradle.match(/versionName\s*=\s*"([^"]+)"/)?.[1] ?? ''
} catch {
  // 读不到时导航只显示「下载」
}

const socialLinks = [
  { icon: 'github', link: repo },
  {
    icon: {
      svg: '<svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg"><path d="M11.984 0A12 12 0 0 0 0 12a12 12 0 0 0 12 12 12 12 0 0 0 12-12A12 12 0 0 0 12 0a12 12 0 0 0-.016 0zm6.09 5.333c.328 0 .593.266.592.593v1.482a.594.594 0 0 1-.593.592H9.777c-.982 0-1.778.796-1.778 1.778v5.63c0 .327.266.592.593.592h5.63c.982 0 1.778-.796 1.778-1.778v-.296a.593.593 0 0 0-.592-.593h-4.15a.592.592 0 0 1-.592-.592v-1.482a.593.593 0 0 1 .593-.592h6.815c.327 0 .593.265.593.592v3.408a4 4 0 0 1-4 4H5.926a.593.593 0 0 1-.593-.593V9.778a4.444 4.444 0 0 1 4.445-4.444h8.296Z"/></svg>',
    },
    link: gitee,
    ariaLabel: 'Gitee',
  },
]

const searchTranslations = {
  zh: {
    button: { buttonText: '搜索文档', buttonAriaLabel: '搜索文档' },
    modal: {
      displayDetails: '显示详细列表',
      resetButtonTitle: '清除查询条件',
      backButtonTitle: '关闭搜索',
      noResultsText: '无法找到相关结果',
      footer: {
        selectText: '选择',
        selectKeyAriaLabel: '选择',
        navigateText: '切换',
        navigateUpKeyAriaLabel: '向上',
        navigateDownKeyAriaLabel: '向下',
        closeText: '关闭',
        closeKeyAriaLabel: '关闭',
      },
    },
  },
  en: {
    button: { buttonText: 'Search', buttonAriaLabel: 'Search documentation' },
    modal: {
      displayDetails: 'Display detailed list',
      resetButtonTitle: 'Reset search criteria',
      backButtonTitle: 'Close search',
      noResultsText: 'No results found',
      footer: {
        selectText: 'Select',
        selectKeyAriaLabel: 'Select',
        navigateText: 'Navigate',
        navigateUpKeyAriaLabel: 'Up',
        navigateDownKeyAriaLabel: 'Down',
        closeText: 'Close',
        closeKeyAriaLabel: 'Close',
      },
    },
  },
  ja: {
    button: { buttonText: '検索', buttonAriaLabel: 'ドキュメントを検索' },
    modal: {
      displayDetails: '詳細リストを表示',
      resetButtonTitle: '検索条件をリセット',
      backButtonTitle: '検索を閉じる',
      noResultsText: '結果が見つかりません',
      footer: {
        selectText: '選択',
        selectKeyAriaLabel: '選択',
        navigateText: '移動',
        navigateUpKeyAriaLabel: '上へ',
        navigateDownKeyAriaLabel: '下へ',
        closeText: '閉じる',
        closeKeyAriaLabel: '閉じる',
      },
    },
  },
}

const commonTheme = (search, editText) => ({
  logo: '/logo.png',
  outline: { level: [2, 3], label: search === searchTranslations.zh ? '本页目录' : search === searchTranslations.en ? 'On this page' : 'このページ' },
  docFooter: search === searchTranslations.zh
    ? { prev: '上一页', next: '下一页' }
    : search === searchTranslations.en
      ? { prev: 'Previous page', next: 'Next page' }
      : { prev: '前のページ', next: '次のページ' },
  lastUpdated: {
    text: search === searchTranslations.zh ? '最后更新于' : search === searchTranslations.en ? 'Last updated' : '最終更新',
  },
  editLink: {
    pattern: `${repo}/edit/master/docs/:path`,
    text: editText,
  },
  search: {
    provider: 'local',
    options: { translations: search },
  },
  socialLinks,
})

const versionLink = (label) => ({ text: version ? `v${version}` : label, link: `${repo}/releases` })

const zhTheme = {
  ...commonTheme(searchTranslations.zh, '在 GitHub 上编辑此页'),
  nav: [
    { text: '使用手册', link: '/guide' },
    {
      text: '配套项目',
      items: [
        { text: 'QwenPaw Node Bridge', link: '/bridge' },
        { text: 'QwenPaw Node Pair', link: '/pair' },
      ],
    },
    {
      text: '开发文档',
      items: [
        { text: '架构说明', link: '/architecture' },
        { text: '插件开发', link: '/plugin-sdk/' },
        { text: '语言包格式', link: '/language-packs' },
        { text: '协议与已知坑', link: `${repo}/blob/master/docs/protocol.md` },
        { text: 'UI 约定', link: `${repo}/blob/master/docs/ui-guidelines.md` },
      ],
    },
    versionLink('下载'),
    { text: 'GitHub', link: repo },
  ],
  sidebar: [
    { text: '使用手册', link: '/guide' },
    {
      text: '入门',
      items: [
        { text: '第一次连接', link: '/guide/connect' },
        { text: '界面结构', link: '/guide/interface' },
      ],
    },
    {
      text: '底栏页面',
      items: [
        { text: '首页', link: '/guide/home' },
        { text: '智能体', link: '/guide/agents' },
        { text: '对话', link: '/guide/chats' },
        { text: '控制台', link: '/guide/console' },
        { text: '终端', link: '/guide/terminal' },
        { text: '收件箱', link: '/guide/inbox' },
      ],
    },
    {
      text: '对话与输入',
      items: [
        { text: '消息显示', link: '/guide/messages' },
        { text: '语音输入', link: '/guide/voice' },
        { text: '字体与外观', link: '/guide/appearance' },
      ],
    },
    {
      text: '功能',
      items: [
        { text: '用量', link: '/guide/usage' },
        { text: '定时任务', link: '/guide/scheduled-tasks' },
        { text: '工作区文件', link: '/guide/workspace' },
        { text: '扩展', link: '/guide/extensions' },
        { text: 'QwenPaw Node 插件', link: '/guide/plugins' },
        { text: '技能与 MCP', link: '/guide/skills-mcp' },
        { text: '配置、智能体与运行时', link: '/guide/config-agents' },
        { text: '终端与 Git', link: '/guide/terminal-git' },
        { text: '管理面功能', link: '/guide/admin' },
      ],
    },
    {
      text: '参考',
      items: [
        { text: '常见问题', link: '/guide/faq' },
        { text: '功能边界', link: '/guide/limits' },
      ],
    },
    {
      text: '配套项目',
      items: [
        { text: 'QwenPaw Node Bridge', link: '/bridge' },
        { text: 'QwenPaw Node Pair', link: '/pair' },
      ],
    },
    {
      text: '开发文档',
      items: [
        {
          text: '架构说明',
          link: '/architecture',
          items: [
            { text: '整体分层', link: '/architecture/layers' },
            { text: '目录职责', link: '/architecture/directories' },
            { text: '状态如何流动', link: '/architecture/state-flow' },
            { text: '本地持久化', link: '/architecture/persistence' },
            { text: '若干不直观的工程决定', link: '/architecture/decisions' },
            { text: '地址解析与网络感知', link: '/architecture/address-resolution' },
            { text: '测试', link: '/architecture/testing' },
            { text: 'UI 层约定', link: '/architecture/ui-conventions' },
          ],
        },
        {
          text: '插件开发',
          link: '/plugin-sdk/',
          items: [
            { text: '快速开始', link: '/plugin-sdk/quickstart' },
            { text: '插件清单', link: '/plugin-sdk/manifest' },
            { text: 'JavaScript API', link: '/plugin-sdk/js-api' },
            { text: '权限与存储', link: '/plugin-sdk/permissions-storage' },
            { text: 'Bridge 数据', link: '/plugin-sdk/bridge-data' },
            { text: '市场索引', link: '/plugin-sdk/market-index' },
            { text: '打包与发布', link: '/plugin-sdk/packaging' },
            { text: '调试', link: '/plugin-sdk/debugging' },
            { text: '常见问题', link: '/plugin-sdk/faq' },
          ],
        },
        { text: '语言包格式', link: '/language-packs' },
        { text: '协议与已知坑', link: `${repo}/blob/master/docs/protocol.md` },
        { text: 'UI 约定', link: `${repo}/blob/master/docs/ui-guidelines.md` },
      ],
    },
  ],
  footer: {
    message: '非官方第三方客户端，与 QwenPaw 的开发团队没有隶属关系。',
    copyright: '代码按 MIT 许可发布',
  },
}

const enTheme = {
  ...commonTheme(searchTranslations.en, 'Edit this page on GitHub'),
  nav: [
    { text: 'User Guide', link: '/en/guide' },
    {
      text: 'Companion Projects',
      items: [
        { text: 'QwenPaw Node Bridge', link: '/en/bridge' },
        { text: 'QwenPaw Node Pair', link: '/en/pair' },
      ],
    },
    {
      text: 'Developer Docs',
      items: [
        { text: 'Architecture', link: '/en/architecture' },
        { text: 'Plugin Development', link: '/en/plugin-sdk/' },
        { text: 'Language Pack Format', link: '/en/language-packs' },
        { text: 'Protocol & Known Issues (Chinese)', link: `${repo}/blob/master/docs/protocol.md` },
        { text: 'UI Guidelines (Chinese)', link: `${repo}/blob/master/docs/ui-guidelines.md` },
      ],
    },
    versionLink('Download'),
    { text: 'GitHub', link: repo },
  ],
  sidebar: [
    { text: 'User Guide', link: '/en/guide' },
    {
      text: 'Getting Started',
      items: [
        { text: 'First Connection', link: '/en/guide/connect' },
        { text: 'Interface', link: '/en/guide/interface' },
      ],
    },
    {
      text: 'Main Tabs',
      items: [
        { text: 'Home', link: '/en/guide/home' },
        { text: 'Agents', link: '/en/guide/agents' },
        { text: 'Chats', link: '/en/guide/chats' },
        { text: 'Console', link: '/en/guide/console' },
        { text: 'Terminal', link: '/en/guide/terminal' },
        { text: 'Inbox', link: '/en/guide/inbox' },
      ],
    },
    {
      text: 'Chat & Input',
      items: [
        { text: 'Message Display', link: '/en/guide/messages' },
        { text: 'Voice Input', link: '/en/guide/voice' },
        { text: 'Fonts & Appearance', link: '/en/guide/appearance' },
      ],
    },
    {
      text: 'Features',
      items: [
        { text: 'Usage', link: '/en/guide/usage' },
        { text: 'Scheduled Tasks', link: '/en/guide/scheduled-tasks' },
        { text: 'Workspace Files', link: '/en/guide/workspace' },
        { text: 'Extensions', link: '/en/guide/extensions' },
        { text: 'QwenPaw Node Plugins', link: '/en/guide/plugins' },
        { text: 'Skills & MCP', link: '/en/guide/skills-mcp' },
        { text: 'Configuration, agents and runtime', link: '/en/guide/config-agents' },
        { text: 'Terminal & Git', link: '/en/guide/terminal-git' },
        { text: 'Admin features', link: '/en/guide/admin' },
      ],
    },
    {
      text: 'Reference',
      items: [
        { text: 'FAQ', link: '/en/guide/faq' },
        { text: 'Limits', link: '/en/guide/limits' },
      ],
    },
    {
      text: 'Companion Projects',
      items: [
        { text: 'QwenPaw Node Bridge', link: '/en/bridge' },
        { text: 'QwenPaw Node Pair', link: '/en/pair' },
      ],
    },
    {
      text: 'Developer Docs',
      items: [
        {
          text: 'Architecture',
          link: '/en/architecture',
          items: [
            { text: 'Layers', link: '/en/architecture/layers' },
            { text: 'Directories', link: '/en/architecture/directories' },
            { text: 'State Flow', link: '/en/architecture/state-flow' },
            { text: 'Persistence', link: '/en/architecture/persistence' },
            { text: 'Engineering Decisions', link: '/en/architecture/decisions' },
            { text: 'Address Resolution', link: '/en/architecture/address-resolution' },
            { text: 'Testing', link: '/en/architecture/testing' },
            { text: 'UI Conventions', link: '/en/architecture/ui-conventions' },
          ],
        },
        {
          text: 'Plugin Development',
          link: '/en/plugin-sdk/',
          items: [
            { text: 'Quick Start', link: '/en/plugin-sdk/quickstart' },
            { text: 'Plugin Manifest', link: '/en/plugin-sdk/manifest' },
            { text: 'JavaScript API', link: '/en/plugin-sdk/js-api' },
            { text: 'Permissions & Storage', link: '/en/plugin-sdk/permissions-storage' },
            { text: 'Bridge Data', link: '/en/plugin-sdk/bridge-data' },
            { text: 'Market Index', link: '/en/plugin-sdk/market-index' },
            { text: 'Packaging & Release', link: '/en/plugin-sdk/packaging' },
            { text: 'Debugging', link: '/en/plugin-sdk/debugging' },
            { text: 'FAQ', link: '/en/plugin-sdk/faq' },
          ],
        },
        { text: 'Language Pack Format', link: '/en/language-packs' },
        { text: 'Protocol & Known Issues (Chinese)', link: `${repo}/blob/master/docs/protocol.md` },
        { text: 'UI Guidelines (Chinese)', link: `${repo}/blob/master/docs/ui-guidelines.md` },
      ],
    },
  ],
  footer: {
    message: 'Unofficial third-party client, not affiliated with the QwenPaw team.',
    copyright: 'Released under the MIT License',
  },
}

const jaTheme = {
  ...commonTheme(searchTranslations.ja, 'GitHub でこのページを編集'),
  nav: [
    { text: 'ユーザーガイド', link: '/ja/guide' },
    {
      text: '関連プロジェクト',
      items: [
        { text: 'QwenPaw Node Bridge', link: '/ja/bridge' },
        { text: 'QwenPaw Node Pair', link: '/ja/pair' },
      ],
    },
    {
      text: '開発者ドキュメント',
      items: [
        { text: 'アーキテクチャ', link: '/ja/architecture' },
        { text: 'プラグイン開発', link: '/ja/plugin-sdk/' },
        { text: '言語パック形式', link: '/ja/language-packs' },
        { text: 'プロトコルと既知の問題（中国語）', link: `${repo}/blob/master/docs/protocol.md` },
        { text: 'UI 規約（中国語）', link: `${repo}/blob/master/docs/ui-guidelines.md` },
      ],
    },
    versionLink('ダウンロード'),
    { text: 'GitHub', link: repo },
  ],
  sidebar: [
    { text: 'ユーザーガイド', link: '/ja/guide' },
    {
      text: 'はじめに',
      items: [
        { text: '初回接続', link: '/ja/guide/connect' },
        { text: '画面構成', link: '/ja/guide/interface' },
      ],
    },
    {
      text: 'メイン画面',
      items: [
        { text: 'ホーム', link: '/ja/guide/home' },
        { text: 'エージェント', link: '/ja/guide/agents' },
        { text: 'チャット', link: '/ja/guide/chats' },
        { text: 'コンソール', link: '/ja/guide/console' },
        { text: 'ターミナル', link: '/ja/guide/terminal' },
        { text: '受信トレイ', link: '/ja/guide/inbox' },
      ],
    },
    {
      text: 'チャットと入力',
      items: [
        { text: 'メッセージ表示', link: '/ja/guide/messages' },
        { text: '音声入力', link: '/ja/guide/voice' },
        { text: 'フォントと外観', link: '/ja/guide/appearance' },
      ],
    },
    {
      text: '機能',
      items: [
        { text: '使用量', link: '/ja/guide/usage' },
        { text: '定期タスク', link: '/ja/guide/scheduled-tasks' },
        { text: 'ワークスペースファイル', link: '/ja/guide/workspace' },
        { text: '拡張機能', link: '/ja/guide/extensions' },
        { text: 'QwenPaw Node プラグイン', link: '/ja/guide/plugins' },
        { text: 'スキルと MCP', link: '/ja/guide/skills-mcp' },
        { text: '設定、エージェントとランタイム', link: '/ja/guide/config-agents' },
        { text: 'ターミナルと Git', link: '/ja/guide/terminal-git' },
        { text: '管理機能', link: '/ja/guide/admin' },
      ],
    },
    {
      text: 'リファレンス',
      items: [
        { text: 'よくある質問', link: '/ja/guide/faq' },
        { text: '機能の範囲', link: '/ja/guide/limits' },
      ],
    },
    {
      text: '関連プロジェクト',
      items: [
        { text: 'QwenPaw Node Bridge', link: '/ja/bridge' },
        { text: 'QwenPaw Node Pair', link: '/ja/pair' },
      ],
    },
    {
      text: '開発者ドキュメント',
      items: [
        {
          text: 'アーキテクチャ',
          link: '/ja/architecture',
          items: [
            { text: '全体のレイヤー構成', link: '/ja/architecture/layers' },
            { text: 'ディレクトリ構成', link: '/ja/architecture/directories' },
            { text: '状態の流れ', link: '/ja/architecture/state-flow' },
            { text: 'ローカル永続化', link: '/ja/architecture/persistence' },
            { text: '直感的でない設計判断', link: '/ja/architecture/decisions' },
            { text: 'アドレス解決とネットワーク検知', link: '/ja/architecture/address-resolution' },
            { text: 'テスト', link: '/ja/architecture/testing' },
            { text: 'UI レイヤー規約', link: '/ja/architecture/ui-conventions' },
          ],
        },
        {
          text: 'プラグイン開発',
          link: '/ja/plugin-sdk/',
          items: [
            { text: 'クイックスタート', link: '/ja/plugin-sdk/quickstart' },
            { text: 'プラグインマニフェスト', link: '/ja/plugin-sdk/manifest' },
            { text: 'JavaScript API', link: '/ja/plugin-sdk/js-api' },
            { text: '権限とストレージ', link: '/ja/plugin-sdk/permissions-storage' },
            { text: 'Bridge データ', link: '/ja/plugin-sdk/bridge-data' },
            { text: 'マーケットインデックス', link: '/ja/plugin-sdk/market-index' },
            { text: 'パッケージングと公開', link: '/ja/plugin-sdk/packaging' },
            { text: 'デバッグ', link: '/ja/plugin-sdk/debugging' },
            { text: 'よくある質問', link: '/ja/plugin-sdk/faq' },
          ],
        },
        { text: '言語パック形式', link: '/ja/language-packs' },
        { text: 'プロトコルと既知の問題（中国語）', link: `${repo}/blob/master/docs/protocol.md` },
        { text: 'UI 規約（中国語）', link: `${repo}/blob/master/docs/ui-guidelines.md` },
      ],
    },
  ],
  footer: {
    message: '非公式のサードパーティクライアントです。QwenPaw 開発チームとは関係ありません。',
    copyright: 'コードは MIT ライセンスで公開されています',
  },
}

export default defineConfig({
  base,
  srcExclude: ['protocol.md', 'ui-guidelines.md'],
  lastUpdated: true,
  markdown: {
    anchor: { slugify },
  },
  head: [['link', { rel: 'icon', type: 'image/png', href: `${base}logo.png` }]],
  locales: {
    root: {
      label: '简体中文',
      lang: 'zh-CN',
      title: 'QwenPaw Node',
      description: 'QwenPaw 的第三方 Android 客户端，随时以更美观高效的方式访问实例。',
      themeConfig: zhTheme,
    },
    en: {
      label: 'English',
      lang: 'en',
      link: '/en/',
      title: 'QwenPaw Node',
      description: 'A third-party Android client for QwenPaw, designed for a faster and more polished way to access your instances.',
      themeConfig: enTheme,
    },
    ja: {
      label: '日本語',
      lang: 'ja',
      link: '/ja/',
      title: 'QwenPaw Node',
      description: 'QwenPaw のサードパーティ Android クライアント。より美しく効率的にインスタンスへアクセスできます。',
      themeConfig: jaTheme,
    },
  },
})
