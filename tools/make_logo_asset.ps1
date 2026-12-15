# Prepare le logo de l'application pour l'ecran de connexion.
# Part de "logo d'app.jpg", rend transparent le fond blanc relie aux bords,
# retire la marge, puis ecrit app\src\main\res\drawable-nodpi\logo_bazary.png.
# Usage : powershell -ExecutionPolicy Bypass -File tools\make_logo_asset.ps1
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

Add-Type -TypeDefinition @"
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;

public static class BazaryLogoAsset
{
    // Rend transparent le fond clair relie aux bords (les coins du carre
    // arrondi), en preservant les zones claires interieures (le "B" creme).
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

$logo = [BazaryLogoAsset]::RemoveWhiteBackground($bmp, 235)
$bmp.Dispose()

# Boite englobante des pixels visibles (le carre vert arrondi).
$minX = $logo.Width; $minY = $logo.Height; $maxX = -1; $maxY = -1
for ($y = 0; $y -lt $logo.Height; $y++) {
    for ($x = 0; $x -lt $logo.Width; $x++) {
        if ($logo.GetPixel($x, $y).A -gt 8) {
            if ($x -lt $minX) { $minX = $x }
            if ($y -lt $minY) { $minY = $y }
            if ($x -gt $maxX) { $maxX = $x }
            if ($y -gt $maxY) { $maxY = $y }
        }
    }
}
if ($maxX -lt 0) {
    Write-Error "Aucun contenu detecte dans $source"
    exit 1
}

$cropX = $minX
$cropY = $minY
$cropW = $maxX - $minX + 1
$cropH = $maxY - $minY + 1
$rect = New-Object System.Drawing.Rectangle($cropX, $cropY, $cropW, $cropH)

$size = 512
$canvas = New-Object System.Drawing.Bitmap($size, $size)
$g = [System.Drawing.Graphics]::FromImage($canvas)
$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
$g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
$g.Clear([System.Drawing.Color]::Transparent)
$dest = New-Object System.Drawing.Rectangle(0, 0, $size, $size)
$g.DrawImage($logo, $dest, $rect, [System.Drawing.GraphicsUnit]::Pixel)
$g.Dispose()
$logo.Dispose()

$outDir = Join-Path $root "app\src\main\res\drawable-nodpi"
if (-not (Test-Path $outDir)) { New-Item -ItemType Directory -Path $outDir | Out-Null }
$out = Join-Path $outDir "logo_bazary.png"
$canvas.Save($out, [System.Drawing.Imaging.ImageFormat]::Png)
$canvas.Dispose()

Write-Host "Logo prepare : $out ($size x $size, source $($rect.Width)x$($rect.Height))"
