import js from '@eslint/js';
import globals from 'globals';
import reactHooks from 'eslint-plugin-react-hooks';
import reactRefresh from 'eslint-plugin-react-refresh';
import tseslint from 'typescript-eslint';

/**
 * ESLint 扁平配置（ESLint 9+）。
 *
 * 设计原则与后端 checkstyle 一致：**只保留能自动发现真问题的规则**，
 * 缩进、引号、分号、行宽全部交给 Prettier（见 .prettierrc.json），
 * 这里不重复定义格式规则，避免两个工具互相打架。
 *
 * 三档强度：
 *   - js.configs.recommended        基础正确性（未定义变量、无效比较等）
 *   - tseslint.configs.recommended  TypeScript 类型相关（no-explicit-any 等）
 *   - react-hooks / react-refresh   React 特有的易错点
 */
export default tseslint.config(
  {
    // 构建产物与依赖目录不参与检查
    ignores: ['dist/**', 'node_modules/**', '*.min.js'],
  },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  {
    files: ['**/*.{ts,tsx}'],
    languageOptions: {
      ecmaVersion: 2022,
      sourceType: 'module',
      globals: {
        ...globals.browser,
      },
    },
    plugins: {
      'react-hooks': reactHooks,
      'react-refresh': reactRefresh,
    },
    rules: {
      ...reactHooks.configs.recommended.rules,
      // 只导出组件（含常量）—— 否则热更新会整页刷新
      'react-refresh/only-export-components': ['warn', { allowConstantExport: true }],

      // ---- 以下为「Clean Code」相关的收紧项 ----
      // 未使用变量：允许以 _ 开头的占位参数（如事件回调里用不到的第一个参数）
      '@typescript-eslint/no-unused-vars': [
        'error',
        {
          argsIgnorePattern: '^_',
          varsIgnorePattern: '^_',
          caughtErrors: 'all',
          caughtErrorsIgnorePattern: '^_',
        },
      ],
      // any 会静默吃掉类型错误，重点排查
      '@typescript-eslint/no-explicit-any': 'warn',
      // 禁止 console.log 混进提交（warn/error 允许，用于兜底提示）
      'no-console': ['warn', { allow: ['warn', 'error'] }],
      // 禁止 debugger 进仓库
      'no-debugger': 'error',
      // 比较时强制 ===（null 判断除外）
      eqeqeq: ['error', 'smart'],
      // 变量声明后不再重新赋值就用 const
      'prefer-const': 'error',
      // 禁止 var
      'no-var': 'error',
      // 对象字面量简写
      'object-shorthand': ['error', 'always'],
      // 模板字符串优于字符串拼接
      'prefer-template': 'error',
    },
  },
  {
    // 配置文件本身跑在 Node 环境
    files: ['*.config.{js,ts}', 'vite.config.ts'],
    languageOptions: {
      globals: { ...globals.node },
    },
  }
);
