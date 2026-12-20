# Draws docs/brand/aincrad-music-discord.png, the large image Discord shows when a song has no cover
# (DiscordRpcCoordinator.FALLBACK_ICON_URL). Same shapes and colours as app/src/main/res/drawable/ic_launcher_foreground.xml,
# cropped to the ring. Usage: powershell -File docs/brand/render-discord-icon.ps1 -Out docs/brand/aincrad-music-discord.png
param([string]$Out)
Add-Type -AssemblyName System.Drawing
$size = 512
$k = $size / 75.6          # the launcher's 108 grid, cropped to the 75.6 square around the ring
$o = 16.2
function P([double]$v) { [single](($v - $o) * $k) }
$bmp = New-Object System.Drawing.Bitmap $size, $size
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
$g.Clear([System.Drawing.Color]::FromArgb(255, 0x0B, 0x11, 0x19))                 # Black Swordsman background
$gold = [System.Drawing.Color]::FromArgb(255, 0xEA, 0xA6, 0x00)                   # NerveGear gold
$pen = New-Object System.Drawing.Pen $gold, ([single](2.5 * $k))
$g.DrawEllipse($pen, (P 24), (P 24), [single](60 * $k), [single](60 * $k))        # ring, radius 30
$g.FillEllipse((New-Object System.Drawing.SolidBrush $gold), (P 29), (P 29), [single](50 * $k), [single](50 * $k))  # disc, radius 25
$ink = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(255, 0x48, 0x48, 0x48))   # charcoal note
$state = $g.Save()
$g.TranslateTransform((P 49.5), (P 64.0))
$g.RotateTransform(-22)
$g.FillEllipse($ink, [single](-6.5 * $k), [single](-4.6 * $k), [single](13 * $k), [single](9.2 * $k))      # head
$g.Restore($state)
$g.FillRectangle($ink, (P 53.5), (P 40), [single](3 * $k), [single](23 * $k))      # stem
$flag = [System.Drawing.PointF[]]@(
  (New-Object System.Drawing.PointF (P 56.5), (P 40)),
  (New-Object System.Drawing.PointF (P 64.5), (P 46)),
  (New-Object System.Drawing.PointF (P 64.5), (P 53.5)),
  (New-Object System.Drawing.PointF (P 62), (P 51)),
  (New-Object System.Drawing.PointF (P 56.5), (P 47)))
$g.FillPolygon($ink, $flag)
$g.Dispose()
$bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
"saved"
