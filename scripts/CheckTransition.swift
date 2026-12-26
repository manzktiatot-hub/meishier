import Foundation
import AVFoundation
import CoreVideo
import CoreMedia

enum ScanError: Error {case fail(String)}
func fmt(_ n: Double) -> String { String(format: "%.4f", n) }
struct Arguments {
    var path = ""
    var from: Double = 0
    var to = Double.infinity
    var frames = false
    init() throws {
        var args = CommandLine.arguments.dropFirst().makeIterator()
        while let value = args.next() {
            switch value {
                case "--from","--to":
                    guard let next = args.next(), let t = Double(next), t >= 0, t.isFinite else {
                        throw ScanError.fail("invalid seconds for " + value)
                    }
                    if value == "--from" {from = t} else {to = t}
                case "--frames": frames = true
                default:
                    guard !value.hasPrefix("--"), path.isEmpty else {throw ScanError.fail("unexpected argument " + value)}
                    path = value
            }
        }
        guard !path.isEmpty,from < to else {
            throw ScanError.fail("Usage: check recording.mp4 [--from seconds] [--to seconds] [--frames]")
        }
    }
}

struct Metrics {
    let mean: Double
    let nearZero: Double
    let darkEdges: Double
    // Near-zero is measured against the *decoded* Y' range (0..255 vs 16..235).
    var black: Bool {mean <= 1.6 && nearZero >= 0.998}
    // A separate diagnostic for a nearly black field with a centered loading label.
    // A black artwork or the intro of a video may also qualify.
    var background: Bool {black || (nearZero >= 0.85 && darkEdges >= 0.985)}
    var status: String {black ? "BLACK" : (background ? "FIELD" : "-")}
}

struct ROI {
    let x0,x1,y0,y1,edge: Int
    let horizontal: Bool
    init(width w: Int, height h: Int, transform t: CGAffineTransform) {
        // 80% wide, 36% of display width high. Center on the video (just above nav bar).
        // Adjust for portrait footage stored as a rotated landscape track.
        horizontal = abs(t.a) >= abs(t.c)
        let dw = horizontal ? w : h, dh = horizontal ? h : w
        let inset = max(0, dw/10)
        let half = min(dw*18/100, dh/8)
        let mid = dh*(dh > dw ? 475 : 500)/1000
        let axis = horizontal ? t.d : t.b
        let cy = axis < 0 ? dh-mid : mid
        edge = dw/8
        x0 = horizontal ? inset : cy-half
        x1 = horizontal ? dw-inset : cy+half
        y0 = horizontal ? cy-half : inset
        y1 = horizontal ? cy+half : dw-inset
    }
    func scan(_ buffer: CVPixelBuffer) throws -> Metrics {
        let format = CVPixelBufferGetPixelFormatType(buffer)
        let full = format == kCVPixelFormatType_420YpCbCr8BiPlanarFullRange
        guard full || format == kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange,
              CVPixelBufferLockBaseAddress(buffer, .readOnly) == kCVReturnSuccess else {
            throw ScanError.fail("unexpected pixel format or lock failure")
        }
        defer {CVPixelBufferUnlockBaseAddress(buffer, .readOnly)}
        guard let p = CVPixelBufferGetBaseAddressOfPlane(buffer, 0),x0>=0,y0>=0,x1>x0,y1>y0,
              x1 <= CVPixelBufferGetWidthOfPlane(buffer,0),y1 <= CVPixelBufferGetHeightOfPlane(buffer,0) else {
            throw ScanError.fail("invalid luma plane")
        }
        let line = CVPixelBufferGetBytesPerRowOfPlane(buffer, 0)
        let black = full ? 0 : 16, width = full ? 255 : 219
        let threshold = full ? 6 : 21  // <= 6/255 normalized
        var sum = 0, dark = 0, sides = 0, sideDark = 0
        for y in y0..<y1 {
            let row = p.advanced(by:y*line).assumingMemoryBound(to:UInt8.self)
            for x in x0..<x1 {
                let v = Int(row[x])
                sum += min(max(v-black,0),width)
                let zero = v <= threshold ? 1 : 0
                dark += zero
                if horizontal ? (x < x0+edge || x >= x1-edge) : (y < y0+edge || y >= y1-edge) {
                    sideDark += zero
                    sides += 1
                }
            }
        }
        let n = Double((y1-y0)*(x1-x0))
        return Metrics(mean:Double(sum)*255/n/Double(width), nearZero:Double(dark)/n, darkEdges:Double(sideDark)/Double(max(sides,1)))
    }
}

struct Frame {
    let index:Int
    let start:Double
    let duration:Double
    let stats:Metrics
}

func scan(_ args:Arguments) async throws {
    let asset = AVURLAsset(url: URL(fileURLWithPath: args.path))
    guard let track = try await asset.loadTracks(withMediaType:.video).first else {throw ScanError.fail("No video track")}
    let transform = try await track.load(.preferredTransform)
    let source = try await track.load(.formatDescriptions).first
    let full = source.flatMap {CMFormatDescriptionGetExtension($0,extensionKey:kCMFormatDescriptionExtension_FullRangeVideo) as? Bool} ?? false
    let format = full ? kCVPixelFormatType_420YpCbCr8BiPlanarFullRange : kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange
    let reader = try AVAssetReader(asset:asset)
    let output = AVAssetReaderTrackOutput(track:track,outputSettings:[kCVPixelBufferPixelFormatTypeKey as String:format])
    output.alwaysCopiesSampleData = false
    guard reader.canAdd(output) else {throw ScanError.fail("Cannot configure decoder")}
    reader.add(output)
    guard reader.startReading() else {throw reader.error ?? ScanError.fail("Cannot start decoder")}
    var time0:Double?, rows = [Frame]()
    while let sample = output.copyNextSampleBuffer() {
        guard let pb = CMSampleBufferGetImageBuffer(sample) else {throw ScanError.fail("missing decoded frame")}
        let pts = CMSampleBufferGetPresentationTimeStamp(sample).seconds
        guard pts.isFinite else {throw ScanError.fail("missing pts")}
        if time0 == nil {time0 = pts}
        let t = pts-time0!
        guard t >= (rows.last?.start ?? 0) else {throw ScanError.fail("nonmonotonic pts")}
        let roi = ROI(width:CVPixelBufferGetWidth(pb), height:CVPixelBufferGetHeight(pb), transform:transform)
        if rows.isEmpty && !args.frames {
            let range = CVPixelBufferGetPixelFormatType(pb) == kCVPixelFormatType_420YpCbCr8BiPlanarFullRange ? "0-255" : "16-235"
            print("Y-range="+range+" ROI=(\(roi.x0),\(roi.y0))..(\(roi.x1),\(roi.y1)) normalized=0..255 seconds relative to first frame")
        }
        rows.append(Frame(index:rows.count,start:t,duration:CMSampleBufferGetDuration(sample).seconds,stats:try roi.scan(pb)))
    }
    guard reader.status == .completed else {throw reader.error ?? ScanError.fail("incomplete video")}
    guard let last = rows.last else {throw ScanError.fail("empty file")}
    let steps = zip(rows,rows.dropFirst()).map { $1.start-$0.start }.sorted()
    let median = steps.isEmpty ? 0 : steps[steps.count/2]
    let lastEnd = last.start + (last.duration.isFinite && last.duration>0 ? last.duration : median)
    func end(_ i:Int) -> Double {min(args.to,i+1<rows.count ? rows[i+1].start : lastEnd)}
    func start(_ i:Int) -> Double {max(rows[i].start,args.from)}
    let selected = rows.indices.filter {end($0)>start($0)}
    guard let a = selected.first, let b = selected.last else {throw ScanError.fail("No frames in interval")}
    if args.frames {
        print("frame\tstart_s\tend_s\tmean_Y\tnear_black_pct\tsides_black_pct\tclass")
        for i in selected {
            let s = rows[i].stats
            print([String(i),fmt(start(i)),fmt(end(i)),fmt(s.mean),fmt(100*s.nearZero),fmt(100*s.darkEdges),s.status].joined(separator:"\t"))
        }
        return
    }
    print("frames=\(selected.count) t=[\(fmt(start(a))),\(fmt(end(b)))) medianStep=\(fmt(median)) maxStep=\(fmt(steps.last ?? 0))")
    func report(_ label:String,_ qualifies:(Metrics)->Bool) {
        var count=0,runs=0,total:Double=0,longest:Double=0
        var i=a
        while i<=b {
            if !qualifies(rows[i].stats) {i+=1; continue}
            let first=i
            while i<=b && qualifies(rows[i].stats) {i+=1}
            let length=end(i-1)-start(first)
            count+=i-first; runs+=1; total+=length; longest=max(length,longest)
            let prev=first>a ? fmt(rows[first-1].stats.mean) : "n/a"
            let next=i<=b ? fmt(rows[i].stats.mean) : "n/a"
            print("\(label) frames \(first)..\(i-1) t=[\(fmt(start(first))),\(fmt(end(i-1)))) dt=\(fmt(length)) Y_before=\(prev) Y_after=\(next)")
        }
        print("\(label) frames=\(count) runs=\(runs) total_s=\(fmt(total)) longest_s=\(fmt(longest))")
    }
    report("BLACK",{$0.black})
    report("FIELD(incl.BLACK)",{$0.background})
    let darkest = selected.min {rows[$0].stats.mean < rows[$1].stats.mean}!
    print("Darkest frame \(darkest), context: index start_s mean_Y near_black_pct class")
    for i in max(a,darkest-3)...min(b,darkest+3){
        let s=rows[i].stats
        print("\(i) \(fmt(start(i))) \(fmt(s.mean)) \(fmt(100*s.nearZero)) \(s.status)")
    }
}
@main struct Main {
    static func main() async {
        do {try await scan(Arguments())}
        catch {FileHandle.standardError.write(Data("\(error)\n".utf8));exit(1)}
    }
}
