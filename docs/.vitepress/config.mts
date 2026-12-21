import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vitepress'

const base = '/QwenPaw-Node/'
const repo = 'https://github.com/csdeTR/QwenPaw-Node'
const gitee = 'https://gitee.com/csdetr/QwenPaw-Node'

// 版本号与 Gradle 配置同源，发版改 versionName 后导航自动跟随
let version = ''
try {
  const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
  const gradle = readFileSync(resolve(root, 'app/build.gradle.kts'), 'utf8')
  version = gradle.match(/versionName\s*=\s*"([^"]+)"/)?.[1] ?? ''
} catch {
  // 读不到时导航只显示「下载」
}

export default defineConfig({
  base,
  lang: 'zh-CN',
  title: 'QwenPaw Node',
  description: 'QwenPaw 的第三方 Android 客户端，随时以更美观高效的方式访问实例。',
  head: [['link', { rel: 'icon', type: 'image/png', href: `${base}logo.png` }]],
  srcExclude: ['protocol.md', 'ui-guidelines.md'],
  lastUpdated: true,
  themeConfig: {
    logo: '/logo.png',
    nav: [
      { text: '使用手册', link: '/guide' },
      {
        text: '开发文档',
        items: [
          { text: '架构说明', link: '/architecture' },
          { text: '语言包格式', link: '/language-packs' },
          { text: '协议与已知坑', link: `${repo}/blob/master/docs/protocol.md` },
          { text: 'UI 约定', link: `${repo}/blob/master/docs/ui-guidelines.md` },
        ],
      },
      { text: version ? `v${version}` : '下载', link: `${repo}/releases` },
      { text: 'GitHub', link: repo },
    ],
    sidebar: [
      { text: '使用手册', link: '/guide' },
      {
        text: '开发文档',
        items: [
          { text: '架构说明', link: '/architecture' },
          { text: '语言包格式', link: '/language-packs' },
        ],
      },
    ],
    outline: { level: [2, 3], label: '本页目录' },
    docFooter: { prev: '上一页', next: '下一页' },
    lastUpdated: { text: '最后更新于' },
    editLink: {
      pattern: `${repo}/edit/master/docs/:path`,
      text: '在 GitHub 上编辑此页',
    },
    search: {
      provider: 'local',
      options: {
        translations: {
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
      },
    },
    socialLinks: [
      { icon: 'github', link: repo },
      {
        icon: {
          svg: '<svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg"><path d="M11.984 0A12 12 0 0 0 0 12a12 12 0 0 0 12 12 12 12 0 0 0 12-12A12 12 0 0 0 12 0a12 12 0 0 0-.016 0zm6.09 5.333c.328 0 .593.266.592.593v1.482a.594.594 0 0 1-.593.592H9.777c-.982 0-1.778.796-1.778 1.778v5.63c0 .327.266.592.593.592h5.63c.982 0 1.778-.796 1.778-1.778v-.296a.593.593 0 0 0-.592-.593h-4.15a.592.592 0 0 1-.592-.592v-1.482a.593.593 0 0 1 .593-.592h6.815c.327 0 .593.265.593.592v3.408a4 4 0 0 1-4 4H5.926a.593.593 0 0 1-.593-.593V9.778a4.444 4.444 0 0 1 4.445-4.444h8.296Z"/></svg>',
        },
        link: gitee,
        ariaLabel: 'Gitee',
      },
    ],
    footer: {
      message: '非官方第三方客户端，与 QwenPaw 的开发团队没有隶属关系。',
      copyright: '代码按 MIT 许可发布',
    },
  },
})
