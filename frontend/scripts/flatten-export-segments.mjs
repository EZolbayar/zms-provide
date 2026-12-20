// Next.js 16-ийн static export (output: "export") Windows дээр segment prefetch файлуудыг буруу замаар
// бичдэг алдааг засна.
//
// Client дараах хавтгай нэрээр хүсдэг:   dashboard/__next.!KGFkbWluKQ.dashboard.__PAGE__.txt
// Windows дээр build хийвэл ингэж гардаг: dashboard/__next.!KGFkbWluKQ/dashboard/__PAGE__.txt
//
// Шалтгаан: next/dist/export нь segment-ийн замыг path.relative-аар авдаг (Windows дээр "\" тусгаарлагчтай),
// харин convertSegmentPathToStaticExportFilename зөвхөн "/"-г "." болгодог. Үлдсэн "\" нь хавтас болж
// бичигдэнэ. Linux/macOS дээр файл аль хэдийн хавтгай тул энэ скрипт юу ч өөрчлөхгүй.
//
// Хэрэглээ: node scripts/flatten-export-segments.mjs [out хавтас]  (package.json-ийн postbuild ажиллуулна)

import { existsSync } from "node:fs";
import { mkdir, readdir, rename, rm } from "node:fs/promises";
import path from "node:path";

const SEGMENT_DIR_PREFIX = "__next.";

const outDir = path.resolve(process.argv[2] ?? "out");
if (!existsSync(outDir)) {
    console.log(`[flatten-export-segments] ${outDir} алга (static export биш), алгасав.`);
    process.exit(0);
}

/** dir доторх бүх файлын харьцангуй замыг "/" тусгаарлагчтайгаар буцаана. */
async function listFiles(dir, prefix = "") {
    const files = [];
    for (const entry of await readdir(dir, { withFileTypes: true })) {
        const relative = prefix ? `${prefix}/${entry.name}` : entry.name;
        if (entry.isDirectory()) {
            files.push(...(await listFiles(path.join(dir, entry.name), relative)));
        } else {
            files.push(relative);
        }
    }
    return files;
}

/** "__next."-ээр эхэлсэн хавтас бүрийг хавтгай нэртэй файлууд болгоно. */
async function flatten(dir) {
    let moved = 0;
    for (const entry of await readdir(dir, { withFileTypes: true })) {
        if (!entry.isDirectory() || entry.name === "_next") {
            continue;
        }
        const child = path.join(dir, entry.name);
        if (!entry.name.startsWith(SEGMENT_DIR_PREFIX)) {
            moved += await flatten(child);
            continue;
        }
        for (const relative of await listFiles(child)) {
            const flatName = `${entry.name}.${relative.split("/").join(".")}`;
            const target = path.join(dir, flatName);
            await mkdir(path.dirname(target), { recursive: true });
            await rename(path.join(child, ...relative.split("/")), target);
            moved++;
        }
        await rm(child, { recursive: true, force: true });
    }
    return moved;
}

const moved = await flatten(outDir);
console.log(`[flatten-export-segments] ${moved} segment файлыг хавтгай нэр рүү шилжүүлэв.`);
