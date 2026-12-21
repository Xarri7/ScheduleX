#if canImport(PDFKit)
import PDFKit
import CoreGraphics

enum CollegePDF {
    static func read(_ data: Data) throws -> CollegeDraft {
        guard data.count <= 20_000_000, let doc = PDFDocument(data: data), !doc.isEncrypted,
              (1...20).contains(doc.pageCount) else { throw PDFIssue("Нужен открытый PDF до 20 МБ и 20 страниц.") }
        var pages = [Grid]()
        for n in 0..<doc.pageCount {
            try Task.checkCancellation()
            let grid = try autoreleasepool { () throws -> Grid in
                guard let page = doc.page(at: n), page.rotation == 0, let ref = page.pageRef,
                      let text = page.string as NSString?, (1...100000).contains(page.numberOfCharacters)
                else { throw PDFIssue("Нужна страница без поворота с текстовым слоем.") }
                let box = ref.getBoxRect(.mediaBox)
                var grid = try borders(ref, box)
                for i in 0..<page.numberOfCharacters {
                    guard i < text.length, ![10,13].contains(text.character(at: i)) else { continue }
                    guard let selected = page.selection(for: NSRange(location: i, length: 1)),
                          let c = selected.string, !c.isEmpty, c != "\n", c != "\r" else { continue }
                    let b = selected.bounds(for: page)
                    guard !b.isEmpty, b.intersects(box) else { continue }
                    let g = Glyph(x: b.minX-box.minX, y: box.maxY-b.midY, width: b.width, value: c)
                    if let last = grid.glyphs.last, last.value == c, abs(last.x-g.x) < 0.05, abs(last.y-g.y) < 0.05 { continue }
                    grid.glyphs.append(g)
                }
                #if SWIFT_PACKAGE
                print("GRID size", text.length, page.numberOfCharacters, grid.glyphs.count, box)
                #endif
                return grid
            }
            pages.append(grid)
        }
        do { return try CollegeTable.parse(pages) }
        catch {
            #if SWIFT_PACKAGE
            for p in pages {
                print("GRID", p.glyphs.count, p.lines.count, CollegeTable.cluster(p.columns).prefix(25))
                print("LINES", CollegeTable.cluster(p.lines.map(\.y)).prefix(18))
                print("TEXT", p.glyphs.sorted { $0.y < $1.y }.prefix(12))
            }
            #endif
            throw error
        }
    }

    // Map PDF coordinates to top-down bitmap rows. Detect continuous dark edges
    // separately in each direction, so merged cells keep their own row spans.
    private static func borders(_ page: CGPDFPage, _ box: CGRect) throws -> Grid {
        let scale = 5
        guard (1...1600).contains(box.width), (1...1600).contains(box.height),
              box.width * box.height <= 1_200_000 else { throw PDFIssue("Слишком большой формат страницы.") }
        let w = Int(ceil(box.width))*scale, h = Int(ceil(box.height))*scale
        guard let ctx = CGContext(data: nil, width: w, height: h, bitsPerComponent: 8,
            bytesPerRow: w, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue),
            let data = ctx.data else { throw PDFIssue("Не удалось прочитать сетку.") }
        defer { withExtendedLifetime(ctx) {} }
        ctx.setFillColor(gray: 1, alpha: 1)
        ctx.fill(CGRect(x: 0, y: 0, width: w, height: h))
        ctx.setShouldAntialias(false)
        ctx.scaleBy(x: CGFloat(scale), y: CGFloat(scale))
        ctx.translateBy(x: -box.minX, y: -box.minY)
        ctx.drawPDFPage(page)
        ctx.flush()
        let pixels = data.assumingMemoryBound(to: UInt8.self)
        var grid = Grid()
        let factor = Double(scale)
        var spans = [Int](repeating: 0, count: w)
        for y in 0..<h {
            var run = 0
            for x in 0..<w {
                if pixels[y*w+x] < 90 {
                    run += 1
                    spans[x] += 1
                    if spans[x] == scale * 12 { grid.columns.append(Double(x)/factor) }
                } else {
                    if run >= scale * 12 {
                        grid.lines.append((Double(x-run)/factor,Double(x)/factor,Double(y)/factor))
                    }
                    run = 0
                    spans[x] = 0
                }
            }
        }
        return grid
    }
}
#endif
