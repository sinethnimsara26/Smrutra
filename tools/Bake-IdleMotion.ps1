param([Parameter(Mandatory)][string]$RifeDirectory,
      [Parameter(Mandatory)][string]$Scratch,
      [string]$Assets = "android/app/build/localCastAssets/cast",
      [int[]]$Days = (1..7), [switch]$Lesson, [string]$Scout)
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
    public static void Pack(string folder, string raw, int start, int w, int h, int padX, int padY, bool quick, int count) {
        byte[] row=new byte[w*h*4*count];
        for(int i=0;i<count;i++){
            // Accelerate through occlusions where the palm crosses the torso.
            int[] fast = {0,1,2,3,4,5,7,22,24,25,26,27,28,29,30};
            int frame = count==31 ? i : count==21 ? (i<10 ? i : i+10) : quick ? fast[i] : (w == 256 ? 2*i+1 : i);
            using(var b=new Bitmap(Path.Combine(folder,(start+frame).ToString("D8")+".png"))){
                var bits=b.LockBits(new Rectangle(padX,padY,w,h),ImageLockMode.ReadOnly,PixelFormat.Format32bppArgb);
                for(int y=0;y<h;y++){
                    int dst=(y*w*count+i*w)*4;
                    Marshal.Copy(IntPtr.Add(bits.Scan0,y*bits.Stride),row,dst,w*4);
                    for(int x=dst;x<dst+w*4;x+=4){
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
if ($Lesson) {
    $src=(New-Item -ItemType Directory -Force "$root/lessonIn").FullName
    $out=(New-Item -ItemType Directory -Force "$root/lessonOut").FullName
    $dest=(New-Item -ItemType Directory -Force "$Assets/bridges").FullName
    $walk=@()
    foreach($i in (0,1,2,3,4,6,7,8,9,10,11,12,13,14)){
        $name=if($i -lt 6){"victory"}else{"settle"}
        $idx=$i%6
        if($i -ge 6){$idx=$i-6}
        $walk+=@{file="$Assets/motion/$name.webp";crop="crop=288:288:$(288*($idx%3)):$(288*[Math]::Floor($idx/3)),";id="v$i"}
    }
    foreach($look in "crop","beach","v-neck","coral","cobalt","day1","day2","day3","day4","day5","day6","day7"){
        foreach($pose in "think","ready","again","ready","hard","ready","good","ready","easy"){
            $file="$Assets/ratings/$look-$pose.webp"
            if($look.StartsWith("day")){
                $style=@{think="think"; ready="ready"; again="reflect"; hard="support"; good="thumb"; easy="laugh"}[$pose]
                $file="$Assets/wardrobe/$($look.Substring(3))/lesson-$style.webp"
            }
            $walk+=@{file=$file;crop="";id="$look-$pose"}
        }
    }
    for($i=0;$i -lt $walk.Count;$i++){
        $item=$walk[$i]
        $fx="[1:v]$($item.crop)scale=256:256:flags=lanczos,format=rgba[fg];[0:v][fg]overlay=format=rgb,format=rgb24"
        & ffmpeg -v error -y -f lavfi -i color=c=0x00ff00:s=256x256 -i $item.file -filter_complex $fx -frames:v 1 "$src/$($i.ToString('D4')).png"
        if($LASTEXITCODE){throw $item.file}
    }
    & "$rife/rife-ncnn-vulkan.exe" -i $src -o $out -m "$rife/rife-v4.6" -n ($walk.Count*32) -f '%08d.png' -j 2:2:2
    if($LASTEXITCODE){throw "RIFE failed"}
    for($i=0;$i -lt $walk.Count-1;$i++){
        $a=$walk[$i].id
        $b=$walk[$i+1].id
        if($i -lt 13){$key=$a}
        elseif($a -like '*-ready'){$key=$b}
        elseif($a -like '*-think'){$key=$a}
        else{continue}
        $count=if($key -notmatch '-(again|good|easy)$'){15}elseif($key -like 'day*'){21}else{31}
        [IdleBake]::Pack($out,"$root/lesson.raw",2+32*$i,256,256,0,0,($key -like "day*"),$count)
        & ffmpeg -v error -y -f rawvideo -pixel_format bgra -video_size "$($count*256)x256" -i "$root/lesson.raw" -frames:v 1 -c:v libwebp -q:v 94 "$dest/$key.webp"
        if($LASTEXITCODE){throw $key}
    }
    return
}
if ($Scout) {
    $Days = @(1)
    $order = 0,30,31,32
    $tiles = @()
    foreach ($x in 108,620,1150) {
        $tile="$root/scout-$x.png"
        & ffmpeg -v error -y -i $Scout -vf "crop=400:724:${x}:0,scale=164:296:flags=lanczos,pad=180:304:8:4:color=black@0" -frames:v 1 $tile
        if ($LASTEXITCODE) { throw $tile }
        $tiles += $tile
    }
    & ffmpeg -v error -y -i $tiles[0] -i $tiles[1] -i $tiles[2] -filter_complex "hstack=inputs=3,pad=1080:304:0:0:color=black@0" -lossless 1 "$Assets/idle/1/scout.webp"
    if ($LASTEXITCODE) { throw "Scout poses" }
}
foreach($day in $Days) {
    $src=(New-Item -ItemType Directory -Force "$root/input$day").FullName
    $out=(New-Item -ItemType Directory -Force "$root/output$day").FullName
    $dest=(New-Item -ItemType Directory -Force "$Assets/idle/$day").FullName
    & ffmpeg -v error -y -i "$Assets/idle/$day.webp" -pix_fmt bgra -f rawvideo "$root/$day.raw"
    if($LASTEXITCODE){throw "Cannot decode day $day"}
    if ($Scout) {
        & ffmpeg -v error -y -i "$Assets/idle/1/scout.webp" -pix_fmt bgra -f rawvideo "$root/scout.raw"
        if ($LASTEXITCODE) { throw "Scout sheet" }
        [IO.File]::WriteAllBytes("$root/$day.raw",([byte[]]([IO.File]::ReadAllBytes("$root/$day.raw")+[IO.File]::ReadAllBytes("$root/scout.raw"))))
    }
    [IdleBake]::Prepare("$root/$day.raw",$src,$order)
    & "$rife/rife-ncnn-vulkan.exe" -i $src -o $out -m "$rife/rife-v4.6" -n ($order.Count*16) -f '%08d.png' -j 2:2:2
    if($LASTEXITCODE){throw "RIFE failed for day $day"}
    $done=@{}
    for($i=0;$i -lt $order.Count-1;$i++){
        $a=$order[$i]
        $b=$order[$i+1]
        if($done["$b-$a"] -or $done["$a-$b"]){continue}
        $done["$a-$b"]=$true
        [IdleBake]::Pack($out,"$root/strip.raw",2+16*$i,180,304,6,8,($false),15)
        & ffmpeg -v error -y -f rawvideo -pixel_format bgra -video_size 2700x304 -i "$root/strip.raw" -frames:v 1 -c:v libwebp -q:v 85 "$dest/$a-$b.webp"
        if($LASTEXITCODE){throw "Failed $day/$a-$b"}
    }
}
