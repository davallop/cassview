package app.cassview;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.*;

enum Glyph implements Icon {
    DATABASE, TABLE, KEY, COLUMN, REFRESH, SEARCH, HISTORY, STAR, FILE, SETTINGS, PLAY, SAVE, EXPORT, PLUS, CLOSE, LEFT, RIGHT, PANEL, IMPORT, CONNECT;

    public int getIconWidth() {return 18;}
    public int getIconHeight() {return 18;}
    public void paintIcon(Component c, Graphics graphics, int x, int y) {
        var g=(Graphics2D)graphics.create();
        g.translate(x,y);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(c.getForeground());
        g.setStroke(new BasicStroke(1.45f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        switch(this) {
            case DATABASE -> {
                g.drawOval(2,2,14,5);
                g.drawLine(2,5,2,13);g.drawLine(16,5,16,13);
                g.drawArc(2,6,14,6,180,180);g.drawArc(2,10,14,6,180,180);
            }
            case TABLE -> {
                g.drawRoundRect(2,3,14,12,2,2);g.drawLine(2,7,16,7);
                g.drawLine(2,11,16,11);g.drawLine(7,7,7,15);
            }
            case COLUMN -> {g.drawRoundRect(5,3,8,12,2,2);g.drawLine(5,7,13,7);}
            case KEY -> {
                g.setColor(new Color(0xd28c26));g.drawOval(9,2,7,7);
                line(g,10,8,3,15,2,14);g.drawLine(5,13,7,15);
            }
            case REFRESH -> {g.drawArc(3,3,12,12,45,295);line(g,10,6,15,6,15,1);}
            case SEARCH -> {g.drawOval(2,2,10,10);g.drawLine(11,11,16,16);}
            case HISTORY -> {g.drawArc(3,3,12,12,175,310);line(g,1,5,3,9,7,7);line(g,9,6,9,9,12,11);}
            case STAR -> line(g,9,1,11,6,17,7,13,11,14,16,9,13,4,16,5,11,1,7,7,6,9,1);
            case FILE -> {line(g,4,2,11,2,15,6,15,16,4,16,4,2);line(g,10,2,10,7,15,7);}
            case SETTINGS -> {for(int i=0;i<3;i++){int a=4+i*5,b=i==1?11:5;g.drawLine(2,a,b-2,a);g.drawOval(b-2,a-2,4,4);g.drawLine(b+2,a,16,a);}}
            case PLAY -> g.fillPolygon(new int[]{4,15,4},new int[]{2,9,16},3);
            case SAVE -> {line(g,2,2,12,2,16,6,16,16,2,16,2,2);g.drawRect(5,10,8,6);g.drawLine(6,5,10,5);}
            case IMPORT,EXPORT -> {
                line(g,2,12,2,16,16,16,16,12);
                g.drawLine(9,2,9,12);
                if(this==EXPORT) line(g,5,8,9,12,13,8); else line(g,5,6,9,2,13,6);
            }
            case PLUS -> {g.drawLine(3,9,15,9);g.drawLine(9,3,9,15);}
            case CLOSE -> {g.drawLine(5,5,13,13);g.drawLine(5,13,13,5);}
            case LEFT -> line(g,11,4,6,9,11,14);
            case RIGHT -> line(g,7,4,12,9,7,14);
            case PANEL -> {g.drawRoundRect(2,3,14,12,2,2);g.drawLine(7,3,7,15);}
            case CONNECT -> {line(g,5,2,5,6,13,6,13,2);line(g,3,6,3,9,6,12,12,12,15,9,15,6,3,6);g.drawLine(9,12,9,16);}
        }
        g.dispose();
    }
    private static void line(Graphics2D g,int... points) {
        var path=new Path2D.Float();
        path.moveTo(points[0],points[1]);
        for(int i=2;i<points.length;i+=2) path.lineTo(points[i],points[i+1]);
        g.draw(path);
    }
}
