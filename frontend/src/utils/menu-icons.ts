import type { Component } from 'vue'
import {
  Activity,
  Archive,
  Bell,
  BellRing,
  Bot,
  Briefcase,
  Building2,
  BookOpen,
  Calendar,
  ChartBar,
  ChartColumn,
  ChartLine,
  ChartPie,
  ClipboardList,
  Clock,
  Cog,
  Columns3,
  Compass,
  Contact,
  Copy,
  Cpu,
  CreditCard,
  Database,
  Download,
  ExternalLink,
  Eye,
  EyeOff,
  File,
  Files,
  FileText,
  Flag,
  Folder,
  FolderOpen,
  Funnel,
  Gauge,
  Globe,
  Grid2x2,
  History,
  Home,
  IdCard,
  KeyRound,
  Layers,
  LayoutDashboard,
  LayoutGrid,
  Link,
  List,
  ListTree,
  Lock,
  Mail,
  Map,
  Menu,
  MessageSquare,
  MessagesSquare,
  Navigation,
  Package,
  Pencil,
  Phone,
  Plus,
  Puzzle,
  Receipt,
  RefreshCw,
  Rocket,
  RotateCcw,
  Search,
  Send,
  Server,
  Settings,
  Share2,
  ShieldAlert,
  ShieldCheck,
  ShoppingCart,
  Sparkles,
  Star,
  Table,
  Table2,
  Tag,
  Tags,
  Terminal,
  Timer,
  Trash2,
  TrendingUp,
  Truck,
  Upload,
  User,
  UserCheck,
  UserPlus,
  Users,
  Wallet,
  Wrench,
  Zap,
} from 'lucide-vue-next'

export const menuIconGroupKeys = [
  'nav',
  'people',
  'system',
  'files',
  'data',
  'comm',
  'time',
  'actions',
  'business',
] as const

export type MenuIconGroupKey = (typeof menuIconGroupKeys)[number]

export interface MenuIconEntry {
  name: string
  component: Component
  group: MenuIconGroupKey
  keywords: string[]
}

export interface MenuIconSection {
  group: MenuIconGroupKey
  icons: MenuIconEntry[]
}

export const menuIconEntries: MenuIconEntry[] = [
  { name: 'home', component: Home, group: 'nav', keywords: ['首页', '主页', 'home'] },
  { name: 'layout-dashboard', component: LayoutDashboard, group: 'nav', keywords: ['仪表盘', '看板', 'dashboard', 'panel'] },
  { name: 'gauge', component: Gauge, group: 'nav', keywords: ['仪表', '性能', 'gauge'] },
  { name: 'compass', component: Compass, group: 'nav', keywords: ['导航', '方向', 'navigate'] },
  { name: 'map', component: Map, group: 'nav', keywords: ['地图', '位置', 'location'] },
  { name: 'navigation', component: Navigation, group: 'nav', keywords: ['导航', '指针', 'navigation'] },
  { name: 'menu', component: Menu, group: 'nav', keywords: ['菜单', '目录', 'menu'] },
  { name: 'layout-grid', component: LayoutGrid, group: 'nav', keywords: ['网格', '应用', 'apps', 'grid'] },
  { name: 'grid-2x2', component: Grid2x2, group: 'nav', keywords: ['网格', '方块', 'grid'] },
  { name: 'list', component: List, group: 'nav', keywords: ['列表', 'list'] },
  { name: 'list-tree', component: ListTree, group: 'nav', keywords: ['树', '层级', 'tree', 'hierarchy'] },
  { name: 'columns-3', component: Columns3, group: 'nav', keywords: ['分栏', '列', 'columns'] },

  { name: 'users', component: Users, group: 'people', keywords: ['用户', '人员', '团队', 'users', 'team'] },
  { name: 'user', component: User, group: 'people', keywords: ['用户', '个人', 'profile'] },
  { name: 'user-plus', component: UserPlus, group: 'people', keywords: ['新增用户', '邀请', 'add user'] },
  { name: 'user-check', component: UserCheck, group: 'people', keywords: ['用户审核', '认证', 'verified'] },
  { name: 'id-card', component: IdCard, group: 'people', keywords: ['证件', '身份', 'identity', 'id'] },
  { name: 'contact', component: Contact, group: 'people', keywords: ['联系人', '通讯录', 'contact'] },

  { name: 'settings', component: Settings, group: 'system', keywords: ['设置', '配置', 'config'] },
  { name: 'wrench', component: Wrench, group: 'system', keywords: ['工具', '维护', '维修', 'tools'] },
  { name: 'cog', component: Cog, group: 'system', keywords: ['齿轮', '系统', 'system', 'gear'] },
  { name: 'shield-check', component: ShieldCheck, group: 'system', keywords: ['安全', '防护', '权限', 'security', 'shield'] },
  { name: 'shield-alert', component: ShieldAlert, group: 'system', keywords: ['安全警告', '风险', 'risk', 'alert'] },
  { name: 'lock', component: Lock, group: 'system', keywords: ['锁', '加密', 'secure', 'lock'] },
  { name: 'key-round', component: KeyRound, group: 'system', keywords: ['密钥', '钥匙', 'key'] },
  { name: 'bell', component: Bell, group: 'system', keywords: ['通知', '提醒', 'notification'] },
  { name: 'bell-ring', component: BellRing, group: 'system', keywords: ['通知', '响铃', 'notification', 'ring'] },
  { name: 'server', component: Server, group: 'system', keywords: ['服务器', '服务端', 'host'] },
  { name: 'cpu', component: Cpu, group: 'system', keywords: ['处理器', '芯片', 'hardware'] },
  { name: 'terminal', component: Terminal, group: 'system', keywords: ['终端', '命令行', 'console'] },

  { name: 'file-text', component: FileText, group: 'files', keywords: ['文档', '文件', 'document', 'file'] },
  { name: 'files', component: Files, group: 'files', keywords: ['文件', '归档', 'files'] },
  { name: 'file', component: File, group: 'files', keywords: ['文件', 'file'] },
  { name: 'folder', component: Folder, group: 'files', keywords: ['文件夹', '目录', 'folder'] },
  { name: 'folder-open', component: FolderOpen, group: 'files', keywords: ['打开文件夹', 'folder'] },
  { name: 'archive', component: Archive, group: 'files', keywords: ['归档', '存档', 'archive'] },
  { name: 'clipboard-list', component: ClipboardList, group: 'files', keywords: ['清单', '任务', 'tasks', 'clipboard'] },
  { name: 'book-open', component: BookOpen, group: 'files', keywords: ['手册', '文档', 'book', 'manual'] },

  { name: 'database', component: Database, group: 'data', keywords: ['数据库', '存储', 'db'] },
  { name: 'chart-bar', component: ChartBar, group: 'data', keywords: ['图表', '柱状图', 'chart', 'bar'] },
  { name: 'chart-line', component: ChartLine, group: 'data', keywords: ['图表', '折线图', 'chart', 'line', 'trend'] },
  { name: 'chart-pie', component: ChartPie, group: 'data', keywords: ['图表', '饼图', 'chart', 'pie'] },
  { name: 'chart-column', component: ChartColumn, group: 'data', keywords: ['图表', '柱状图', 'chart', 'column'] },
  { name: 'trending-up', component: TrendingUp, group: 'data', keywords: ['趋势', '增长', 'growth'] },
  { name: 'activity', component: Activity, group: 'data', keywords: ['活动', '监控', 'monitor'] },
  { name: 'table', component: Table, group: 'data', keywords: ['表格', 'table'] },
  { name: 'table-2', component: Table2, group: 'data', keywords: ['表格', '工作表', 'sheet'] },

  { name: 'globe', component: Globe, group: 'comm', keywords: ['全球', '网站', 'web', 'world'] },
  { name: 'link', component: Link, group: 'comm', keywords: ['链接', 'link'] },
  { name: 'external-link', component: ExternalLink, group: 'comm', keywords: ['外链', '新窗口', 'external', 'open'] },
  { name: 'mail', component: Mail, group: 'comm', keywords: ['邮件', '邮箱', 'email'] },
  { name: 'message-square', component: MessageSquare, group: 'comm', keywords: ['消息', '评论', 'message', 'chat'] },
  { name: 'messages-square', component: MessagesSquare, group: 'comm', keywords: ['会话', '群聊', 'chat', 'messages'] },
  { name: 'phone', component: Phone, group: 'comm', keywords: ['电话', 'call'] },
  { name: 'send', component: Send, group: 'comm', keywords: ['发送', 'send'] },

  { name: 'calendar', component: Calendar, group: 'time', keywords: ['日历', '日程', 'schedule'] },
  { name: 'clock', component: Clock, group: 'time', keywords: ['时间', '时钟', 'time'] },
  { name: 'timer', component: Timer, group: 'time', keywords: ['计时器', '倒计时', 'timer'] },
  { name: 'history', component: History, group: 'time', keywords: ['历史', '记录', 'log'] },
  { name: 'rocket', component: Rocket, group: 'time', keywords: ['发布', '上线', 'launch'] },

  { name: 'search', component: Search, group: 'actions', keywords: ['搜索', '查找', 'find'] },
  { name: 'funnel', component: Funnel, group: 'actions', keywords: ['筛选', '过滤', 'filter'] },
  { name: 'download', component: Download, group: 'actions', keywords: ['下载', 'download'] },
  { name: 'upload', component: Upload, group: 'actions', keywords: ['上传', 'upload'] },
  { name: 'refresh-cw', component: RefreshCw, group: 'actions', keywords: ['刷新', '同步', 'refresh', 'sync'] },
  { name: 'rotate-ccw', component: RotateCcw, group: 'actions', keywords: ['重置', '撤销', 'reset', 'undo'] },
  { name: 'plus', component: Plus, group: 'actions', keywords: ['新增', '添加', 'add'] },
  { name: 'pencil', component: Pencil, group: 'actions', keywords: ['编辑', '修改', 'edit'] },
  { name: 'trash-2', component: Trash2, group: 'actions', keywords: ['删除', '移除', 'delete', 'trash'] },
  { name: 'eye', component: Eye, group: 'actions', keywords: ['查看', '可见', 'view'] },
  { name: 'eye-off', component: EyeOff, group: 'actions', keywords: ['隐藏', '不可见', 'hide'] },
  { name: 'copy', component: Copy, group: 'actions', keywords: ['复制', 'duplicate'] },
  { name: 'share-2', component: Share2, group: 'actions', keywords: ['分享', '共享', 'share'] },
  { name: 'star', component: Star, group: 'actions', keywords: ['收藏', '星标', 'favorite'] },
  { name: 'flag', component: Flag, group: 'actions', keywords: ['标记', '旗帜', 'flag'] },
  { name: 'tag', component: Tag, group: 'actions', keywords: ['标签', 'tag'] },
  { name: 'tags', component: Tags, group: 'actions', keywords: ['标签组', 'tags'] },

  { name: 'package', component: Package, group: 'business', keywords: ['包裹', '商品', 'product'] },
  { name: 'shopping-cart', component: ShoppingCart, group: 'business', keywords: ['购物车', '购物', 'cart', 'shop'] },
  { name: 'credit-card', component: CreditCard, group: 'business', keywords: ['支付', '银行卡', 'payment', 'card'] },
  { name: 'wallet', component: Wallet, group: 'business', keywords: ['钱包', '余额', 'balance'] },
  { name: 'receipt', component: Receipt, group: 'business', keywords: ['票据', '账单', 'bill'] },
  { name: 'truck', component: Truck, group: 'business', keywords: ['物流', '配送', 'logistics', 'delivery'] },
  { name: 'building-2', component: Building2, group: 'business', keywords: ['组织', '公司', 'org', 'company'] },
  { name: 'briefcase', component: Briefcase, group: 'business', keywords: ['工作', '业务', 'business'] },
  { name: 'puzzle', component: Puzzle, group: 'business', keywords: ['插件', '扩展', 'plugin', 'extension'] },
  { name: 'layers', component: Layers, group: 'business', keywords: ['层级', '图层', 'layers'] },
  { name: 'bot', component: Bot, group: 'business', keywords: ['机器人', 'robot', 'ai'] },
  { name: 'sparkles', component: Sparkles, group: 'business', keywords: ['智能', 'magic', 'ai'] },
  { name: 'zap', component: Zap, group: 'business', keywords: ['快捷', '闪电', 'flash'] },
]

export const menuIconMap: Record<string, Component> = Object.fromEntries(
  menuIconEntries.map((entry) => [entry.name, entry.component]),
)

export function filterMenuIcons(term: string): MenuIconEntry[] {
  const query = term.trim().toLowerCase()
  if (!query) return menuIconEntries
  return menuIconEntries.filter((entry) =>
    entry.name.includes(query) || entry.keywords.some((keyword) => keyword.toLowerCase().includes(query)),
  )
}

export function groupMenuIcons(term: string): MenuIconSection[] {
  const icons = filterMenuIcons(term)
  return menuIconGroupKeys
    .map((group) => ({ group, icons: icons.filter((entry) => entry.group === group) }))
    .filter((section) => section.icons.length > 0)
}
