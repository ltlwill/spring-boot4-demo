import assert from 'node:assert/strict'
import { test } from 'node:test'

const {
  composeFileName,
  fileNameProblem,
  fileExtOf,
  fileKindOf,
  formatFileSize,
  isPreviewable,
  isUploadExtAllowed,
  previewModeOf,
  splitFileName,
} = await import('../src/utils/file.ts')

test('fileExtOf takes the last segment and lowercases the suffix', () => {
  assert.equal(fileExtOf('report.TXT'), 'txt')
  assert.equal(fileExtOf('../docs/report.PDF'), 'pdf')
  assert.equal(fileExtOf('C:\\docs\\a.PNG'), 'png')
  assert.equal(fileExtOf('测试文档.txt'), 'txt')
  assert.equal(fileExtOf('README'), '')
  assert.equal(fileExtOf('trailing.'), '')
  assert.equal(fileExtOf(''), '')
  assert.equal(fileExtOf(null), '')
})

test('file kinds drive icons, tones and preview availability', () => {
  assert.equal(fileKindOf('png'), 'image')
  assert.equal(fileKindOf('MP4'), 'video')
  assert.equal(fileKindOf('wav'), 'audio')
  assert.equal(fileKindOf('7z'), 'archive')
  assert.equal(fileKindOf('docx'), 'doc')
  assert.equal(fileKindOf('xlsx'), 'sheet')
  assert.equal(fileKindOf('pptx'), 'slide')
  assert.equal(fileKindOf('pdf'), 'pdf')
  assert.equal(fileKindOf('txt'), 'text')
  assert.equal(fileKindOf('html'), 'text')
  assert.equal(fileKindOf('js'), 'text')
  assert.equal(fileKindOf('css'), 'text')
  assert.equal(fileKindOf('java'), 'text')
  assert.equal(fileKindOf('cmd'), 'text')
  assert.equal(fileKindOf('bat'), 'text')
  assert.equal(fileKindOf('json'), 'text')
  assert.equal(fileKindOf('yml'), 'text')
  assert.equal(fileKindOf('yaml'), 'text')
  assert.equal(fileKindOf('sh'), 'text')
  assert.equal(fileKindOf('exe'), 'other')
  assert.equal(fileKindOf(null), 'other')

  for (const ext of ['png', 'jpg', 'pdf', 'txt', 'mp4', 'mp3', 'docx', 'xlsx', 'pptx', 'html', 'js', 'css', 'java', 'cmd', 'bat', 'json', 'yml', 'yaml', 'sh']) {
    assert.equal(isPreviewable(ext), true, ext)
  }
  for (const ext of ['doc', 'xls', 'ppt', 'zip', 'exe', '']) {
    assert.equal(isPreviewable(ext), false, ext)
  }
})

test('previewModeOf picks the in-app renderer per extension', () => {
  assert.equal(previewModeOf('png'), 'image')
  assert.equal(previewModeOf('JPG'), 'image')
  assert.equal(previewModeOf('mp4'), 'video')
  assert.equal(previewModeOf('mp3'), 'audio')
  assert.equal(previewModeOf('pdf'), 'pdf')
  assert.equal(previewModeOf('txt'), 'text')
  assert.equal(previewModeOf('csv'), 'text')
  assert.equal(previewModeOf('html'), 'text')
  assert.equal(previewModeOf('js'), 'text')
  assert.equal(previewModeOf('css'), 'text')
  assert.equal(previewModeOf('java'), 'text')
  assert.equal(previewModeOf('cmd'), 'text')
  assert.equal(previewModeOf('bat'), 'text')
  assert.equal(previewModeOf('json'), 'text')
  assert.equal(previewModeOf('yml'), 'text')
  assert.equal(previewModeOf('yaml'), 'text')
  assert.equal(previewModeOf('sh'), 'text')
  assert.equal(previewModeOf('md'), 'markdown')
  assert.equal(previewModeOf('docx'), 'docx')
  assert.equal(previewModeOf('xlsx'), 'xlsx')
  assert.equal(previewModeOf('pptx'), 'pptx')
  assert.equal(previewModeOf('doc'), 'none')
  assert.equal(previewModeOf('xls'), 'none')
  assert.equal(previewModeOf('exe'), 'none')
  assert.equal(previewModeOf(null), 'none')
  assert.equal(previewModeOf(''), 'none')
})

test('isUploadExtAllowed follows the server-side extension whitelist', () => {
  assert.equal(isUploadExtAllowed('png', ['txt', 'png']), true)
  assert.equal(isUploadExtAllowed('PNG', ['txt', 'png']), true)
  assert.equal(isUploadExtAllowed('exe', ['txt', 'png']), false)
  assert.equal(isUploadExtAllowed('exe', []), true)
  assert.equal(isUploadExtAllowed('exe', null), true)
})

test('formatFileSize uses binary units with compact decimals', () => {
  assert.equal(formatFileSize(0), '0 B')
  assert.equal(formatFileSize(1023), '1023 B')
  assert.equal(formatFileSize(1024), '1 KB')
  assert.equal(formatFileSize(1536), '1.5 KB')
  assert.equal(formatFileSize(1048576), '1 MB')
  assert.equal(formatFileSize(12582912), '12 MB')
  assert.equal(formatFileSize(1024 * 1024 * 1024), '1 GB')
  assert.equal(formatFileSize(null), '-')
  assert.equal(formatFileSize(undefined), '-')
  assert.equal(formatFileSize(-1), '-')
  assert.equal(formatFileSize(Number.NaN), '-')
})

test('splitFileName separates an editable base from the fixed extension', () => {
  assert.deepEqual(splitFileName('report.txt'), { base: 'report', ext: 'txt' })
  assert.deepEqual(splitFileName('../notes/report.TXT', 'txt'), { base: 'report', ext: 'txt' })
  assert.deepEqual(splitFileName('测试文档.pdf'), { base: '测试文档', ext: 'pdf' })
  assert.deepEqual(splitFileName('无扩展名'), { base: '无扩展名', ext: '' })
  assert.deepEqual(splitFileName('archive.tar.gz'), { base: 'archive.tar', ext: 'gz' })
  assert.deepEqual(splitFileName('abc', 'png'), { base: 'abc', ext: 'png' })
})

test('composeFileName trims the base and applies a lowercase extension', () => {
  assert.equal(composeFileName(' 新名字 ', 'TXT'), '新名字.txt')
  assert.equal(composeFileName('report', ''), 'report')
  assert.equal(composeFileName('report', null), 'report')
})

test('fileNameProblem rejects blank, path-like and overlong names', () => {
  assert.equal(fileNameProblem('', 'txt'), 'blank')
  assert.equal(fileNameProblem('   ', 'txt'), 'blank')
  assert.equal(fileNameProblem('a/b', 'txt'), 'invalid')
  assert.equal(fileNameProblem('a\\b', 'txt'), 'invalid')
  assert.equal(fileNameProblem('bad\u0000name', 'txt'), 'invalid')
  assert.equal(fileNameProblem('n'.repeat(251), 'txt'), null)
  assert.equal(fileNameProblem('n'.repeat(252), 'txt'), 'tooLong')
  assert.equal(fileNameProblem('  ', ''), 'blank')
})
