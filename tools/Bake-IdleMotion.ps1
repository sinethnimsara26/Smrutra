param([Parameter(Mandatory)][string]$RifeDirectory,
      [Parameter(Mandatory)][string]$Scratch,
      [string]$Assets = "android/app/build/localCastAssets/cast",
      [int[]]$Days = (1..7))
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -ReferencedAssemblies System.Drawing -TypeDefinition @"
using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.IO;
using System.Runtime.InteropServices;
public static class IdleBake {
    public static void Prepare(string rgb, string folder, int[] order) {
        byte[] sheet = File.ReadAllBytes(rgb);
        int n=0;
        foreach (int cell in order) {
            // Composite on a saturated green matte outside the wardrobe palette.
            using (var b = new Bitmap(192,320,PixelFormat.Format32bppArgb)) {
                var rect = new Rectangle(0,0,192,320);
                var bits = b.LockBits(rect, ImageLockMode.WriteOnly,b.PixelFormat);
                byte[] pixels = new byte[192*320*4];
                for(int y=0;y<320;y++) for(int x=0;x<192;x++){
                    int dst=(y*192+x)*4;
                    pixels[dst+3]=255;
                    pixels[dst+1]=255;
                    if(x<6||x>=186||y<8||y>=312)continue;
                    int src=((cell/6*304+y-8)*1080+cell%6*180+x-6)*4;
                    int a=sheet[src+3];
                    for(int c=0;c<3;c++)pixels[dst+c]=(byte)((sheet[src+c]*a+127)/255+(c==1?255-a:0));
                }
                Marshal.Copy(pixels,0,bits.Scan0,pixels.Length);
                b.UnlockBits(bits);
                using (var rgb24 = b.Clone(rect,PixelFormat.Format24bppRgb)) rgb24.Save(Path.Combine(folder,(n++).ToString("D4")+".png"),ImageFormat.Png);
            }
        }
    }
    public static void Pack(string folder, string raw, int start) {
        byte[] row=new byte[180*304*4*7];
        for(int i=0;i<7;i++){
            using(var b=new Bitmap(Path.Combine(folder,(start+i).ToString("D8")+".png"))){
                var bits=b.LockBits(new Rectangle(6,8,180,304),ImageLockMode.ReadOnly,PixelFormat.Format32bppArgb);
                for(int y=0;y<304;y++){
                    int dst=(y*180*7+i*180)*4;
                    Marshal.Copy(IntPtr.Add(bits.Scan0,y*bits.Stride),row,dst,180*4);
                    for(int x=dst;x<dst+720;x+=4){
                        int green=row[x+1]-Math.Max(row[x],row[x+2]);
                        if(green<22)continue;
                        int a=Math.Max(0,(244-green)*255/222);
                        row[x+3]=(byte)a;
                        if(a==0)continue;
                        for(int c=0;c<3;c++)
                            row[x+c]=(byte)Math.Min(255,Math.Max(0,(row[x+c]-(c==1?255-a:0))*255/a));
                    }
                }
                b.UnlockBits(bits);
            }
        }
        File.WriteAllBytes(raw,row);
    }
}
"@
# Adjacent edges cover all phrases. Reverse playback shares the same images.
$order = 0,1,2,3,2,4,5,0,6,7,8,9,10,11,0,12,13,14,0,15,16,17,0,17,12,16,0,5,4,15,14,0,11,9,8,7,6,0,18,19,20,21,22,23,24,25,26,27,28,29,24,25,29
$root=(New-Item -Force -ItemType Directory $Scratch).FullName
$rife=(Resolve-Path $RifeDirectory).Path
foreach($day in $Days) {
    $src=(New-Item -ItemType Directory -Force "$root/input$day").FullName
    $out=(New-Item -ItemType Directory -Force "$root/output$day").FullName
    $dest=(New-Item -ItemType Directory -Force "$Assets/idle/$day").FullName
    & ffmpeg -v error -y -i "$Assets/idle/$day.webp" -pix_fmt bgra -f rawvideo "$root/$day.raw"
    if($LASTEXITCODE){throw "Cannot decode day $day"}
    [IdleBake]::Prepare("$root/$day.raw",$src,$order)
    & "$rife/rife-ncnn-vulkan.exe" -i $src -o $out -m "$rife/rife-v4.6" -n ($order.Count*8) -f '%08d.png' -j 2:2:2
    if($LASTEXITCODE){throw "RIFE failed for day $day"}
    $done=@{}
    for($i=0;$i -lt $order.Count-1;$i++){
        $a=$order[$i]
        $b=$order[$i+1]
        if($done["$b-$a"] -or $done["$a-$b"]){continue}
        $done["$a-$b"]=$true
        [IdleBake]::Pack($out,"$root/strip.raw",2+8*$i)
        & ffmpeg -v error -y -f rawvideo -pixel_format bgra -video_size 1260x304 -i "$root/strip.raw" -frames:v 1 -c:v libwebp -q:v 89 "$dest/$a-$b.webp"
        if($LASTEXITCODE){throw "Failed $day/$a-$b"}
    }
}
