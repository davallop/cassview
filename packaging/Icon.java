import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

// Build launcher artwork with only the JDK. Run java packaging/Icon.java.
class Icon {
    static byte[] render(int size)throws IOException {
        var image=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(size/256.,size/256.);
        g.setPaint(new GradientPaint(0,0,new Color(0x244562),190,240,new Color(0x0b1628)));
        g.fillRoundRect(4,4,248,248,58,58);
        for(int i=2;i>=0;i--){
            int y=43+i*48;
            g.setPaint(new GradientPaint(48,y,new Color(0x23adac),194,y,new Color(0x65e5cd)));
            g.fillRect(48,y+25,160,40);
            g.fillOval(48,y+40,160,50);
            g.setColor(new Color(0x12283e));
            g.fillOval(48,y-2,160,59);
            if(i==0){g.setColor(new Color(0xb4fff0));g.fillOval(48,y-3,160,50);}
        }
        g.dispose();
        var out=new ByteArrayOutputStream();
        ImageIO.write(image,"png",out);
        return out.toByteArray();
    }
    public static void main(String[] args)throws Exception {
        var path=Path.of("src/main/resources");
        Files.createDirectories(path);
        Files.write(path.resolve("cassview.png"),render(256));
        int[] sizes={16,24,32,48,64,128,256};
        var header=ByteBuffer.allocate(6+16*sizes.length).order(ByteOrder.LITTLE_ENDIAN);
        header.putShort((short)0).putShort((short)1).putShort((short)sizes.length);
        var data=new ByteArrayOutputStream();
        for(int size:sizes){
            var png=render(size);
            header.put((byte)size).put((byte)size).putShort((short)0).putShort((short)1).putShort((short)32);
            header.putInt(png.length).putInt(header.capacity()+data.size());
            data.write(png);
        }
        try(var out=Files.newOutputStream(Path.of("packaging/CassView.ico"))){
            out.write(header.array());data.writeTo(out);
        }
    }
}
