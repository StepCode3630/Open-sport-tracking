// Check local inline Markdown links and ATX headings used in this repository.
const { execFileSync } = require('node:child_process')
const { readFileSync, statSync } = require('node:fs')
const { dirname, resolve } = require('node:path')

const files = execFileSync('git', ['ls-files', '-z', '--cached', '--others',
    '--exclude-standard', '--', '*.md'], { encoding: 'utf8' }).split('\0').filter(Boolean)
const headings = new Map()
const links = []

for (const file of files) {
    const ids = new Set()
    headings.set(resolve(file), ids)
    let fence
    const lines = readFileSync(file, 'utf8').split(/\r?\n/)
    lines.forEach((line, index) => {
        const marker = line.match(/^ {0,3}(`{3,}|~{3,})/)?.[1]
        if (fence) {
            if (marker?.startsWith(fence)) fence = undefined
            return
        }
        if (marker) {
            fence = marker
            return
        }
        const title = line.match(/^ {0,3}#{1,6}\s+(.+)/)?.[1]
        if (title) {
            const base = title.trim().toLowerCase().replace(/[^\p{L}\p{M}\p{N}_ -]/gu, '').replaceAll(' ', '-')
            let id = base
            for (let n = 1; ids.has(id); n++) id = base + '-' + n
            ids.add(id)
        }
        for (const [, url] of line.replace(/`[^`]*`/g, '').matchAll(/\]\(([^)\s]+)\)/g)) {
            if (!/^(?:[a-z][\w+.-]*:|\/\/)/i.test(url)) links.push({ file, line: index + 1, url })
        }
    })
}

for (const { file, line, url } of links) {
    try {
        const [path, anchor] = url.split('#')
        const target = path ? resolve(dirname(file), decodeURIComponent(path)) : resolve(file)
        statSync(target)
        if (anchor && target.endsWith('.md') && !headings.get(target)?.has(decodeURIComponent(anchor))) {
            throw new Error('Missing heading')
        }
    } catch (error) {
        console.error(file + ':' + line, url, error.message)
        process.exitCode = 1
    }
}
console.log('Checked', links.length, 'local links in', files.length, 'Markdown files.')
