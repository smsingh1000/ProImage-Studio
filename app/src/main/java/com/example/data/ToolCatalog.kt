package com.example.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolCategory(
    val title: String,
    val shortTitle: String,
    val isOnlineAi: Boolean = false
) {
    COMPRESS("Compress & Size", "Compress"),
    RESIZE_DPI("Resize & DPI", "DPI"),
    GOVT_PASSPORT("Govt Exam & Passport", "Passport"),
    TRANSFORM_SOCIAL("Crop, Split & Social", "Transform"),
    FORMAT_PDF("Format & PDF Suite", "PDF"),
    CREATORS("Merge, Sign & Creators", "Creators"),
    EFFECTS_BG("Effects, Censor & BG", "Effects"),
    AI_SMART("AI Smart Tools", "AI Tools", isOnlineAi = true),
    DEV_FORMATS("Advanced Formats & Dev", "Dev Formats"),
    INDIAN_ID_EXAMS("Indian ID & Exam Specials", "ID & Exams"),
    METADATA_PRIVACY("Metadata & Privacy", "EXIF"),
    ADVANCED_PDF("Advanced PDF Utilities", "Adv PDF"),
    CREATIVE_UTILS("Creative & Utility Lab", "Creative"),
    VIDEO_GIF_STUDIO("Video & GIF Studio", "Video/GIF"),
    ECOMMERCE_DOCS("E-Commerce, Word & PDF Pro", "Docs Pro")
}

enum class ToolId(
    val title: String,
    val subtitle: String,
    val category: ToolCategory,
    val icon: ImageVector,
    val keywords: String,
    val isOnlineAi: Boolean = false
) {
    // 1. Exact Size Compressor & Increaser
    EXACT_COMPRESSOR(
        title = "Exact Size Compressor",
        subtitle = "Hit 5KB, 20KB, 50KB, 100KB+ with binary search",
        category = ToolCategory.COMPRESS,
        icon = Icons.Rounded.Compress,
        keywords = "compress compressor size kb mb 5kb 10kb 15kb 20kb 25kb 30kb 40kb 50kb 60kb 70kb 80kb 90kb 100kb 150kb 200kb 300kb 500kb 1mb 2mb bulk zip reduce कम छोटा साइज कम्प्रेस"
    ),
    SIZE_INCREASER(
        title = "Increase Image Size",
        subtitle = "Safely boost JPG size to target KB/MB",
        category = ToolCategory.COMPRESS,
        icon = Icons.Rounded.TrendingUp,
        keywords = "increase increaser size kb mb boost pad jpeg comment बढ़ाएं बड़ा साइज"
    ),

    // 2. Resizer & DPI Studio
    RESIZER_UNITS(
        title = "Resizer (PX / CM / MM / IN)",
        subtitle = "Aspect lock, bulk resize & exact print size",
        category = ToolCategory.RESIZE_DPI,
        icon = Icons.Rounded.AspectRatio,
        keywords = "resize resizer pixel px cm mm inch aspect bulk dimensions आकार रीसाइज पिक्सेल सेमी"
    ),
    DPI_STUDIO(
        title = "DPI Checker & Converter",
        subtitle = "Rewrite real JPEG JFIF & PNG pHYs headers",
        category = ToolCategory.RESIZE_DPI,
        icon = Icons.Rounded.HighQuality,
        keywords = "dpi ppi 100 200 300 600 metadata jfif phys header डीपीआई क्वालिटी"
    ),

    // 3. Govt Exam, ID & Passport Studio
    PASSPORT_SHEET(
        title = "Passport Photo & A4 Sheet",
        subtitle = "3.5×4.5cm, 2×2\" + printable A4 grid with cut lines",
        category = ToolCategory.GOVT_PASSPORT,
        icon = Icons.Rounded.Badge,
        keywords = "passport photo 3.5x4.5 35x45mm 2x2 3x4 4x6 600x600 square crop png a4 print sheet cut lines पासपोर्ट फोटो शीट"
    ),
    EXAM_PRESETS(
        title = "SSC / UPSC / PAN Presets",
        subtitle = "Official size & DPI presets for photo & signature",
        category = ToolCategory.GOVT_PASSPORT,
        icon = Icons.Rounded.AssignmentInd,
        keywords = "ssc upsc psc pan card photo signature 200 dpi 300 dpi 10-20kb 50x20mm परीक्षा पैन कार्ड हस्ताक्षर"
    ),
    NAME_DATE_STRIP(
        title = "Add Name & Date/DOB",
        subtitle = "Clean bottom strip with custom name & exam date",
        category = ToolCategory.GOVT_PASSPORT,
        icon = Icons.Rounded.Subtitles,
        keywords = "name date dob dop strip passport ssc photo नाम तारीख जन्मतिथि"
    ),

    // 4. Crop, Rotate, Split & Social Media
    CROP_ROTATE(
        title = "Crop, Rotate & Shapes",
        subtitle = "Free/ratio, freehand lasso, circle & straighten",
        category = ToolCategory.TRANSFORM_SOCIAL,
        icon = Icons.Rounded.Crop,
        keywords = "crop rotate straighten flip mirror circle rounded polygon freehand lasso transparent png क्रॉप घुमाएं गोल"
    ),
    GRID_SPLITTER(
        title = "Grid Splitter (IG Maker)",
        subtitle = "Split image into rows × columns & download ZIP",
        category = ToolCategory.TRANSFORM_SOCIAL,
        icon = Icons.Rounded.GridView,
        keywords = "split splitter grid instagram 3x3 2x2 carousel zip काटें ग्रिड स्प्लिट"
    ),
    SOCIAL_PRESETS(
        title = "Social Media Presets",
        subtitle = "IG No-Crop, WhatsApp DP, FB & YouTube Banner",
        category = ToolCategory.TRANSFORM_SOCIAL,
        icon = Icons.Rounded.Share,
        keywords = "instagram no crop whatsapp dp facebook profile youtube banner 2560x1440 blur padding सोशल मीडिया"
    ),

    // 5. Format Converter & Complete PDF Suite
    FORMAT_CONVERTER(
        title = "Format Converter & ICO",
        subtitle = "JPG, PNG, WEBP, genuine 24-bit BMP & Favicon ICO",
        category = ToolCategory.FORMAT_PDF,
        icon = Icons.Rounded.Transform,
        keywords = "convert format jpg jpeg png webp bmp ico favicon jfif avif 16 32 64 कन्वर्ट फॉर्मेट बदलें"
    ),
    IMAGE_TO_PDF(
        title = "Image to PDF (Exact KB)",
        subtitle = "Multi-image PDF with 50KB–2MB size presets",
        category = ToolCategory.FORMAT_PDF,
        icon = Icons.Rounded.PictureAsPdf,
        keywords = "image to pdf photo pdf 50kb 100kb 150kb 200kb 250kb 300kb 400kb 500kb 1mb 2mb a4 margin पीडीएफ फोटो से पीडीएफ"
    ),
    PDF_TO_IMAGES(
        title = "PDF to JPG / PNG",
        subtitle = "Render every PDF page offline & download ZIP",
        category = ToolCategory.FORMAT_PDF,
        icon = Icons.Rounded.Collections,
        keywords = "pdf to jpg pdf to png extract pages zip render पीडीएफ से फोटो"
    ),
    PDF_MERGE_SPLIT(
        title = "Merge & Split PDF",
        subtitle = "Combine multiple PDFs or extract page ranges",
        category = ToolCategory.FORMAT_PDF,
        icon = Icons.Rounded.MergeType,
        keywords = "merge pdf split pdf extract range combine जोड़ें तोड़ें पीडीएफ मर्ज"
    ),

    // 6. Merge, Collage, Watermark & Creators
    MERGE_COLLAGE(
        title = "Merge, Join & Collage",
        subtitle = "Photo+Signature joiner & 2/3/4/6 grid collage",
        category = ToolCategory.CREATORS,
        icon = Icons.Rounded.Dashboard,
        keywords = "merge photo signature join horizontal vertical collage grid 2 3 4 6 मर्ज कोलाज जोड़ें"
    ),
    WATERMARK_TEXT_BORDER(
        title = "Watermark, Text & Border",
        subtitle = "Tiled text/logo watermark, opacity, angle & frame",
        category = ToolCategory.CREATORS,
        icon = Icons.Rounded.BrandingWatermark,
        keywords = "watermark logo text border frame opacity angle tiled वॉटरमार्क टेक्स्ट बॉर्डर"
    ),
    SIGNATURE_MAKER(
        title = "Signature Maker",
        subtitle = "Draw smoothly or type cursive → PNG / 10–20KB JPG",
        category = ToolCategory.CREATORS,
        icon = Icons.Rounded.Draw,
        keywords = "signature sign draw cursive transparent png 10kb 20kb jpg हस्ताक्षर सिग्नेचर साइन"
    ),
    TEXT_TO_HANDWRITING(
        title = "Text to Handwriting",
        subtitle = "A4 lined/plain paper with ink styles → PNG or PDF",
        category = ToolCategory.CREATORS,
        icon = Icons.Rounded.EditNote,
        keywords = "text to handwriting paper lined blue black ink a4 pdf हैंडराइटिंग लिखावट"
    ),
    MATH_TO_IMAGE(
        title = "Math / LaTeX to Image",
        subtitle = "Offline formula renderer exported as crisp PNG",
        category = ToolCategory.CREATORS,
        icon = Icons.Rounded.Functions,
        keywords = "latex math formula equation fraction sqrt integral png गणित सूत्र समीकरण"
    ),
    COLOR_PALETTE(
        title = "Color Palette Extractor",
        subtitle = "Extract top 8 dominant colors with HEX & RGB",
        category = ToolCategory.CREATORS,
        icon = Icons.Rounded.Palette,
        keywords = "color palette extractor dominant hex rgb copy रंग पैलेट कलर"
    ),

    // 7. Effects, Filters, Privacy & Quick BG Changer
    EFFECTS_FILTERS(
        title = "Effects & Filters",
        subtitle = "Brightness, contrast, blur, sharpen, B&W, pixel art",
        category = ToolCategory.EFFECTS_BG,
        icon = Icons.Rounded.Tune,
        keywords = "effects filter brightness contrast saturation blur sharpen grayscale bw threshold invert pixel art फिल्टर धुंधला"
    ),
    PRIVACY_CENSOR(
        title = "Blur & Pixelate Censor",
        subtitle = "Brush or drag box to hide faces, IDs & numbers",
        category = ToolCategory.EFFECTS_BG,
        icon = Icons.Rounded.BlurOn,
        keywords = "censor blur pixelate privacy face id hide phone number छुपाएं ब्लर सेंसर"
    ),
    BG_CHANGER(
        title = "Quick Background Changer",
        subtitle = "Chroma remove + erase/restore brush → White/Red/Blue",
        category = ToolCategory.EFFECTS_BG,
        icon = Icons.Rounded.AutoFixHigh,
        keywords = "background remove remover change white red blue transparent brush erase restore बैकग्राउंड हटाएं बदलें"
    ),

    // 8. AI Smart Tools (Online Required)
    AI_OCR(
        title = "AI Image to Text (OCR)",
        subtitle = "Extract Hindi & English text accurately with Gemini",
        category = ToolCategory.AI_SMART,
        icon = Icons.Rounded.DocumentScanner,
        keywords = "ai ocr image to text hindi english extract copy txt scan स्कैन हिंदी अंग्रेजी टेक्स्ट",
        isOnlineAi = true
    ),
    AI_ENHANCER(
        title = "AI Smart Enhancer",
        subtitle = "Intelligent unblur, exposure & background tuning",
        category = ToolCategory.AI_SMART,
        icon = Icons.Rounded.AutoAwesome,
        keywords = "ai enhance enhancer unblur sharp background quality photo एआई सुधार क्वालिटी",
        isOnlineAi = true
    ),

    // 9. Advanced Format & Developer Converters (Offline)
    HEIC_CONVERTER(
        title = "HEIC to JPG / PNG",
        subtitle = "Offline HEIC/HEIF photo decoder & converter",
        category = ToolCategory.DEV_FORMATS,
        icon = Icons.Rounded.PhotoCamera,
        keywords = "heic heif iphone convert jpg png offline फोटो बदलें आईफोन"
    ),
    SVG_CONVERTER(
        title = "SVG to PNG / JPG",
        subtitle = "Render vector SVG files at custom resolution",
        category = ToolCategory.DEV_FORMATS,
        icon = Icons.Rounded.Polyline,
        keywords = "svg vector png jpg render scale resolution एसवीजी वेक्टर"
    ),
    BASE64_STUDIO(
        title = "Base64 ↔ Image Studio",
        subtitle = "Encode Data URI / Raw Base64 or decode to photo",
        category = ToolCategory.DEV_FORMATS,
        icon = Icons.Rounded.Code,
        keywords = "base64 data uri encode decode developer string base 64 बेस64"
    ),
    GIF_STUDIO(
        title = "GIF Maker & Splitter",
        subtitle = "Build animated GIF89a or extract frames as ZIP",
        category = ToolCategory.DEV_FORMATS,
        icon = Icons.Rounded.GifBox,
        keywords = "gif maker animated splitter extract frames delay loop जीआईएफ एनिमेशन"
    ),

    // 10. Indian ID Card & Exam Specials (Offline)
    SIG_BG_CLEANER(
        title = "Signature BG Cleaner",
        subtitle = "Remove paper shadow → crisp ink / 10–20KB JPG",
        category = ToolCategory.INDIAN_ID_EXAMS,
        icon = Icons.Rounded.CleaningServices,
        keywords = "signature cleaner shadow paper white transparent 10kb 20kb clean ink हस्ताक्षर साफ बैकग्राउंड"
    ),
    ID_CARD_MERGER(
        title = "ID Card Front-Back Merger",
        subtitle = "Join Aadhaar, PAN, Voter ID, DL onto A4 / Card PDF",
        category = ToolCategory.INDIAN_ID_EXAMS,
        icon = Icons.Rounded.CreditCard,
        keywords = "aadhaar aadhar pan voter id dl driving license front back merge card a4 pdf आधार पैन वोटर आईडी कार्ड"
    ),
    EXAM_SPECIALS_EXPANDED(
        title = "NEET / JEE / GATE / IBPS",
        subtitle = "SBI, RRB, Police, Left Thumb & Handwritten Decl.",
        category = ToolCategory.INDIAN_ID_EXAMS,
        icon = Icons.Rounded.School,
        keywords = "neet jee gate ibps sbi rrb police left thumb impression handwritten declaration परीक्षा नीट जेईई गेट बैंक रेलवे पुलिस अंगूठा"
    ),

    // 11. Metadata & Privacy Suite (Offline)
    EXIF_VIEWER(
        title = "EXIF / Metadata Viewer",
        subtitle = "Camera, Date, Orientation, ISO & GPS inspector",
        category = ToolCategory.METADATA_PRIVACY,
        icon = Icons.Rounded.Info,
        keywords = "exif metadata viewer camera model date gps location orientation iso मेटाडेटा कैमरा लोकेशन"
    ),
    EXIF_REMOVER(
        title = "EXIF / Metadata Remover",
        subtitle = "Strip all GPS & camera tags for safe sharing",
        category = ToolCategory.METADATA_PRIVACY,
        icon = Icons.Rounded.PrivacyTip,
        keywords = "exif remover strip remove metadata gps privacy clean safe मेटाडेटा हटाएं प्राइवेसी"
    ),

    // 12. Advanced PDF Utilities (Offline)
    PDF_COMPRESSOR(
        title = "Compress Existing PDF",
        subtitle = "Shrink PDF under 100KB, 200KB, 500KB or 1MB",
        category = ToolCategory.ADVANCED_PDF,
        icon = Icons.Rounded.FolderZip,
        keywords = "compress pdf reduce size 100kb 200kb 500kb 1mb shrink पीडीएफ छोटा साइज"
    ),
    PDF_ORGANIZER(
        title = "Organize PDF Pages",
        subtitle = "Rotate 90°/180°, reorder up/down, or delete pages",
        category = ToolCategory.ADVANCED_PDF,
        icon = Icons.Rounded.Reorder,
        keywords = "organize pdf rotate reorder delete page rearrange पीडीएफ व्यवस्थित घुमाएं हटाएं"
    ),
    PDF_WATERMARK_PAGES(
        title = "PDF Page Numbers & Watermark",
        subtitle = "Stamp diagonal text watermark & Page 1 of N",
        category = ToolCategory.ADVANCED_PDF,
        icon = Icons.Rounded.FormatListNumbered,
        keywords = "pdf page numbers watermark stamp diagonal text numbering पीडीएफ पेज नंबर वॉटरमार्क"
    ),

    // 13. Creative & Utility Tools (Offline)
    EYEDROPPER_PICKER(
        title = "Eyedropper Color Picker",
        subtitle = "Tap with magnifier for exact HEX, RGB & HSL",
        category = ToolCategory.CREATIVE_UTILS,
        icon = Icons.Rounded.Colorize,
        keywords = "eyedropper color picker pixel magnifier hex rgb hsl sample रंग पिकर"
    ),
    REPLACE_COLOR(
        title = "Replace Color Tool",
        subtitle = "Swap any color range with adjustable tolerance",
        category = ToolCategory.CREATIVE_UTILS,
        icon = Icons.Rounded.FormatColorFill,
        keywords = "replace color swap change color tolerance chroma रंग बदलें"
    ),
    ARTISTIC_FILTERS(
        title = "Sketch, Sepia & ASCII Art",
        subtitle = "Pencil sketch, vintage, vignette & text ASCII PNG",
        category = ToolCategory.CREATIVE_UTILS,
        icon = Icons.Rounded.Brush,
        keywords = "pencil sketch sepia vintage vignette ascii art text filter स्केच विंटेज सेपिया"
    ),
    MEME_GENERATOR(
        title = "Meme Generator",
        subtitle = "Top/Bottom Impact text with crisp black outline",
        category = ToolCategory.CREATIVE_UTILS,
        icon = Icons.Rounded.SentimentVerySatisfied,
        keywords = "meme generator top bottom impact text caption outline मीम"
    ),
    QR_CODE_STUDIO(
        title = "QR Code Generator & Scanner",
        subtitle = "Text, URL, WiFi, UPI QR PNG + scan from image",
        category = ToolCategory.CREATIVE_UTILS,
        icon = Icons.Rounded.QrCode2,
        keywords = "qr code generator scanner reader wifi upi payment url text png क्यूआर कोड स्कैनर यूपीआई"
    ),

    // 15. Video & GIF Studio (Offline)
    PHOTOS_TO_VIDEO(
        title = "Photos to MP4 Slideshow",
        subtitle = "Combine photos with fade transitions into H.264 MP4",
        category = ToolCategory.VIDEO_GIF_STUDIO,
        icon = Icons.Rounded.Slideshow,
        keywords = "photos to video jpg to mp4 slideshow maker fade reel mp4 वीडियो स्लाइडशो फोटो से वीडियो"
    ),
    VIDEO_TO_JPG(
        title = "MP4 to JPG Frame Extractor",
        subtitle = "Scrub video timeline or auto-extract frames to ZIP",
        category = ToolCategory.VIDEO_GIF_STUDIO,
        icon = Icons.Rounded.VideoLibrary,
        keywords = "mp4 to jpg video frame extractor screenshot scrub zip वीडियो से फोटो फ्रेम"
    ),
    VIDEO_TO_GIF(
        title = "Video to GIF Converter",
        subtitle = "Pick start/end range & FPS to encode animated GIF",
        category = ToolCategory.VIDEO_GIF_STUDIO,
        icon = Icons.Rounded.Animation,
        keywords = "video to gif mp4 gif converter fps clip trim वीडियो से जीआईएफ"
    ),
    GIF_COMPRESS_TEXT(
        title = "GIF Compressor & Text Overlay",
        subtitle = "Shrink GIF frames/size or add styled text captions",
        category = ToolCategory.VIDEO_GIF_STUDIO,
        icon = Icons.Rounded.Gif,
        keywords = "gif compressor reduce size add text caption overlay जीआईएफ कम्प्रेस टेक्स्ट"
    ),

    // 16. Missing PDF, Word & E-Commerce Tools (Offline)
    FLIPKART_LABEL_CROPPER(
        title = "Flipkart 4×6 Label Cropper",
        subtitle = "Auto-crop shipping labels for thermal printing + SKU",
        category = ToolCategory.ECOMMERCE_DOCS,
        icon = Icons.Rounded.LocalShipping,
        keywords = "flipkart label cropper 4x6 shipping thermal sku pdf ecommerce फ्लिपकार्ट लेबल क्रॉप"
    ),
    PDF_INCREASE_SIZE(
        title = "Increase PDF Size (KB/MB)",
        subtitle = "Safely boost PDF size with valid comments (xref safe)",
        category = ToolCategory.ECOMMERCE_DOCS,
        icon = Icons.Rounded.FileUpload,
        keywords = "increase pdf size boost pad kb mb पीडीएफ साइज बढ़ाएं"
    ),
    PDF_NUP(
        title = "N-up PDF (2 / 4 / 6 per Sheet)",
        subtitle = "Arrange multiple PDF pages onto one printable A4",
        category = ToolCategory.ECOMMERCE_DOCS,
        icon = Icons.Rounded.ViewModule,
        keywords = "n-up nup multiple pages per sheet 2 4 6 a4 pdf print एक पेज पर कई"
    ),
    VISUAL_PDF_EDITOR(
        title = "Visual PDF Editor",
        subtitle = "Add text, freehand signature, shapes & whiteout boxes",
        category = ToolCategory.ECOMMERCE_DOCS,
        icon = Icons.Rounded.EditNote,
        keywords = "pdf editor visual annotate text draw signature shape whiteout redact पीडीएफ एडिट साइन"
    ),
    DOCX_CONVERTER(
        title = "Word (.docx) ↔ PDF / JPG",
        subtitle = "Convert .docx→PDF/JPG, Image→.docx & PDF→.docx",
        category = ToolCategory.ECOMMERCE_DOCS,
        icon = Icons.Rounded.Description,
        keywords = "word docx to pdf jpg image to word pdf to word ooxml वर्ड डॉक्स पीडीएफ"
    ),

    // 17. Studio Creators & Metadata Editor (Offline)
    DESIGN_MAKER(
        title = "Design Maker Studio",
        subtitle = "Mini canvas designer with gradients, text, shapes & logo",
        category = ToolCategory.CREATORS,
        icon = Icons.Rounded.DesignServices,
        keywords = "design maker poster banner instagram gradient text logo sticker डिज़ाइन पोस्टर बैनर"
    ),
    INVOICE_GENERATOR(
        title = "GST Invoice Generator",
        subtitle = "Itemized bills with auto GST/tax totals → PDF or PNG",
        category = ToolCategory.CREATORS,
        icon = Icons.Rounded.ReceiptLong,
        keywords = "invoice bill gst tax generator pdf png receipt business चालान बिल जीएसटी"
    ),
    EXIF_EDITOR(
        title = "Edit Metadata (EXIF Editor)",
        subtitle = "Edit JPEG Title, Artist, Copyright, Date & Camera",
        category = ToolCategory.METADATA_PRIVACY,
        icon = Icons.Rounded.EditAttributes,
        keywords = "edit exif metadata author title copyright date camera jpeg मेटाडेटा बदलें एडिट"
    ),

    // 18. Missing Effects, Retouch & Aspect Ratio (Offline)
    ASPECT_RATIO_TOOL(
        title = "Change Aspect Ratio",
        subtitle = "Fit/Pad (blur or solid), Fill/Crop, or Stretch",
        category = ToolCategory.EFFECTS_BG,
        icon = Icons.Rounded.CropFree,
        keywords = "aspect ratio fit pad fill crop stretch 1:1 4:5 16:9 9:16 3:4 अनुपात"
    ),
    MOTION_DEEP_FRY(
        title = "Motion Blur & Deep Fry",
        subtitle = "Directional speed blur & crunchy meme deep-fry pass",
        category = ToolCategory.EFFECTS_BG,
        icon = Icons.Rounded.MotionPhotosOn,
        keywords = "motion blur directional speed deep fry meme crunchy मोशन ब्लर डीप फ्राई"
    ),
    RETOUCH_HEAL(
        title = "Beautify & Blemish Remover",
        subtitle = "Skin smoothing slider + touch spot healing brush",
        category = ToolCategory.EFFECTS_BG,
        icon = Icons.Rounded.FaceRetouchingNatural,
        keywords = "beautify retouch blemish pimple spot heal clone brush smooth skin सुंदरता दाग हटाएं"
    ),

    // 19. Remaining AI Smart Tools (Online AI with Offline Fallback)
    AI_OBJECT_REMOVER(
        title = "Remove Object / Text / Logo",
        subtitle = "Paint mask → Gemini AI edit + offline patch fallback",
        category = ToolCategory.AI_SMART,
        icon = Icons.Rounded.LayersClear,
        keywords = "ai remove object text logo watermark erase inpaint magic ऑब्जेक्ट टेक्स्ट लोगो हटाएं",
        isOnlineAi = true
    ),
    AI_UPSCALER(
        title = "AI Upscaler & Unblur (2×/4×)",
        subtitle = "Gemini clarity boost + offline bicubic sharpen fallback",
        category = ToolCategory.AI_SMART,
        icon = Icons.Rounded.ZoomIn,
        keywords = "ai upscale upscaler super resolution 2x 4x unblur face clarity एआई अपस्केल धुंधला हटाएं",
        isOnlineAi = true
    ),
    AI_FACE_GENERATOR(
        title = "AI Face Portrait Generator",
        subtitle = "Generate realistic synthetic portraits via Gemini",
        category = ToolCategory.AI_SMART,
        icon = Icons.Rounded.Face,
        keywords = "ai face portrait generator synthetic avatar photo generate चेहरा जनरेटर एआई फोटो",
        isOnlineAi = true
    )
}

object ToolCatalog {
    val allTools: List<ToolId> = ToolId.entries
    val allCategories: List<ToolCategory> = ToolCategory.entries

    fun search(query: String, category: ToolCategory? = null): List<ToolId> {
        val trimmed = query.trim().lowercase()
        return allTools.filter { tool ->
            val categoryMatch = category == null || tool.category == category
            if (!categoryMatch) return@filter false
            if (trimmed.isEmpty()) return@filter true
            tool.title.lowercase().contains(trimmed) ||
                tool.subtitle.lowercase().contains(trimmed) ||
                tool.keywords.lowercase().contains(trimmed) ||
                tool.category.title.lowercase().contains(trimmed)
        }
    }
}
