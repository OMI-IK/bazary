# Genere les icones Android de Bazary a partir de "logo d'app.jpg".
# Fond or du splash + logo vert, comme la video de demarrage.
# Usage : powershell -ExecutionPolicy Bypass -File tools\make_icons.ps1
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

Add-Type -TypeDefinition @"
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;


public static class BazaryIconTools
{
    // Rend transparent uniquement le fond clair relie aux bords,
    // en preservant les zones blanches interieures (le "B").
    public static Bitmap RemoveWhiteBackground(Bitmap src, int threshold)
    {
        int w = src.Width, h = src.Height;
        Bitmap dst = new Bitmap(w, h, PixelFormat.Format32bppArgb);
        using (Graphics g = Graphics.FromImage(dst))
        {
            g.DrawImage(src, new Rectangle(0, 0, w, h));
        }

        BitmapData data = dst.LockBits(new Rectangle(0, 0, w, h), ImageLockMode.ReadWrite, PixelFormat.Format32bppArgb);
        int stride = data.Stride;
        int bytes = Math.Abs(stride) * h;
        byte[] buffer = new byte[bytes];
        Marshal.Copy(data.Scan0, buffer, 0, bytes);

        bool[] visited = new bool[w * h];
        Queue<int> queue = new Queue<int>();

        Action<int, int> visit = (x, y) =>
        {
            if (x < 0 || y < 0 || x >= w || y >= h) return;
            int idx = y * w + x;
            if (visited[idx]) return;
            visited[idx] = true;
            int p = y * stride + x * 4;
            byte b = buffer[p], gr = buffer[p + 1], r = buffer[p + 2];
            if (r >= threshold && gr >= threshold && b >= threshold)
            {
                queue.Enqueue(idx);
            }
        };

        for (int x = 0; x < w; x++) { visit(x, 0); visit(x, h - 1); }
        for (int y = 0; y < h; y++) { visit(0, y); visit(w - 1, y); }

        while (queue.Count > 0)
        {
            int idx = queue.Dequeue();
            int x = idx % w, y = idx / w;
            int p = y * stride + x * 4;
            buffer[p + 3] = 0;
            visit(x + 1, y);
            visit(x - 1, y);
            visit(x, y + 1);
            visit(x, y - 1);
        }

        Marshal.Copy(buffer, 0, data.Scan0, bytes);
        dst.UnlockBits(data);
        return dst;
    }
}
"@ -ReferencedAssemblies System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$source = Join-Path $root "logo d'app.jpg"
if (-not (Test-Path $source)) {
    Write-Error "Logo introuvable : $source"
    exit 1
}

$img = [System.Drawing.Image]::FromFile($source)
$bmp = New-Object System.Drawing.Bitmap($img)
$img.Dispose()

$logo = [BazaryIconTools]::RemoveWhiteBackground($bmp, 230)
$bmp.Dispose()

$gold = [System.Drawing.Color]::FromArgb(255, 0xEC, 0xC6, 0x41)

function New-Canvas([int]$size, [bool]$withGold) {
    $canvas = New-Object System.Drawing.Bitmap($size, $size)
    $g = [System.Drawing.Graphics]::FromImage($canvas)
    if ($withGold) { $g.Clear($gold) }
    else { $g.Clear([System.Drawing.Color]::Transparent) }
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    return @($canvas, $g)
}

function Save-Png($canvas, $path) {
    $dir = Split-Path -Parent $path
    if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Path $dir | Out-Null }
    $canvas.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $canvas.Dispose()
}

function Save-Icon([int]$size, [double]$scale, [bool]$withGold, [string]$path) {
    $parts = New-Canvas $size $withGold
    $canvas = $parts[0]
    $g = $parts[1]
    $drawSize = [int][math]::Round($size * $scale)
    $offset = [int][math]::Round(($size - $drawSize) / 2)
    $g.DrawImage($logo, $offset, $offset, $drawSize, $drawSize)
    $g.Dispose()
    Save-Png $canvas $path
}

$res = Join-Path $root "app\src\main\res"

# Icones classiques (toutes densites) : fond or, logo plein cadre.
$legacy = @{ "mipmap-mdpi" = 48; "mipmap-hdpi" = 72; "mipmap-xhdpi" = 96; "mipmap-xxhdpi" = 144; "mipmap-xxxhdpi" = 192 }
foreach ($k in $legacy.Keys) {
    Save-Icon $legacy[$k] 0.96 $true (Join-Path $res "$k\ic_launcher.png")
}

# Icone adaptative : foreground transparent, logo dans la zone de securite.
$fg = @{ "mipmap-mdpi" = 108; "mipmap-hdpi" = 162; "mipmap-xhdpi" = 216; "mipmap-xxhdpi" = 324; "mipmap-xxxhdpi" = 432 }
foreach ($k in $fg.Keys) {
    Save-Icon $fg[$k] 0.72 $false (Join-Path $res "$k\ic_launcher_foreground.png")
}

$logo.Dispose()

# Icone adaptative XML : foreground PNG sur fond or.
$adaptive = @"
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
</adaptive-icon>
"@
Set-Content -Path (Join-Path $res "mipmap-anydpi-v26\ic_launcher.xml") -Value $adaptive -NoNewline

Write-Host "Icones Bazary generees (fond or #ECC641 + logo)."
