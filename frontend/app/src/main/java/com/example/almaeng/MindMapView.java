package com.example.almaeng;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Draws the generated concept map as a compact, hand-drawn style mind map. */
public class MindMapView extends View {
    public interface OnNodeClickListener { void onNodeClick(MindmapData.Node node); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Long, String> learningStatusOverrides = new HashMap<>();
    private final Map<Long, PointF> centers = new LinkedHashMap<>();
    private MindmapData data;
    private String topic = "";
    private Typeface typeface;
    private OnNodeClickListener listener;
    private float downX, downY;
    private int touchSlop;

    public MindMapView(Context context) { super(context); init(); }
    public MindMapView(Context context, AttributeSet attrs) { super(context, attrs); init(); }
    public MindMapView(Context context, AttributeSet attrs, int style) { super(context, attrs, style); init(); }

    private void init() {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setClickable(true);
        touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    }

    public void setOnNodeClickListener(OnNodeClickListener listener) { this.listener = listener; }
    public void setTypeface(Typeface typeface) { this.typeface = typeface; invalidate(); }
    public void setConcept(String topic, int depth) {
        this.topic = topic == null ? "" : topic;
        data = null;
        learningStatusOverrides.clear();
        requestLayout();
        invalidate();
    }
    public void setMindmap(MindmapData data) {
        this.data = data;
        learningStatusOverrides.clear();
        if (data != null && data.sourceText != null && !data.sourceText.isEmpty()) topic = data.sourceText;
        requestLayout();
        invalidate();
    }
    public void updateLearningStatus(long nodeId, String status) {
        if (status == null || status.isEmpty()) return;
        learningStatusOverrides.put(nodeId, status);
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = resolveSize(dp(620), heightSpec);
        setMeasuredDimension(width, height);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getX(); downY = event.getY(); return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            if (Math.abs(event.getX() - downX) <= touchSlop && Math.abs(event.getY() - downY) <= touchSlop) {
                MindmapData.Node node = findNode(event.getX(), event.getY());
                if (node != null && listener != null) { performClick(); listener.onNodeClick(node); }
            }
            return true;
        }
        return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }

    private MindmapData.Node findNode(float x, float y) {
        if (data == null) return null;
        float radius = dp(39);
        for (MindmapData.Node node : data.nodes) {
            PointF point = centers.get(node.id);
            if (point != null && Math.hypot(x - point.x, y - point.y) <= radius) return node;
        }
        return null;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight(), inset = dp(8);
        RectF panel = new RectF(inset, inset, w - inset, h - inset);
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xBFFFFDF8);
        paint.setShadowLayer(dp(2), 0, dp(1), 0x1A292821);
        canvas.drawRoundRect(panel, dp(30), dp(30), paint); paint.clearShadowLayer();
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1)); paint.setColor(0xFFD9CEBB);
        canvas.drawRoundRect(panel, dp(30), dp(30), paint); paint.setStyle(Paint.Style.FILL);
        drawDots(canvas, panel);
        if (data == null || data.nodes.isEmpty()) { drawEmpty(canvas, w, h); return; }
        drawMap(canvas, w, h);
        drawLegend(canvas, w, h);
    }

    private void drawDots(Canvas canvas, RectF panel) {
        int save = canvas.save(); canvas.clipRect(panel);
        paint.setColor(0x1A977D61); paint.setStyle(Paint.Style.FILL);
        float gap = dp(8), radius = dp(0.65f);
        for (float y = panel.top + dp(8); y < panel.bottom; y += gap)
            for (float x = panel.left + dp(8); x < panel.right; x += gap)
                canvas.drawCircle(x, y, radius, paint);
        canvas.restoreToCount(save);
    }

    private void drawEmpty(Canvas canvas, float w, float h) {
        text(dp(16), Typeface.NORMAL, 0xFF6E685E);
        canvas.drawText(topic, w / 2f, h * .46f, paint);
    }

    private void drawMap(Canvas canvas, float w, float h) {
        MindmapData.Node root = findRoot();
        List<MindmapData.Node> branches = new ArrayList<>();
        for (MindmapData.Node n : data.nodes) if (n.id != root.id) branches.add(n);
        centers.clear();
        float centerX = w / 2f, centerY = h * .49f;
        centers.put(root.id, new PointF(centerX, centerY));
        float rx = Math.min(w * .34f, dp(124)), ry = h * .30f;
        int count = Math.max(1, branches.size());
        for (int i = 0; i < branches.size(); i++) {
            double angle = Math.toRadians(-45 + 360.0 * i / count);
            centers.put(branches.get(i).id, new PointF(centerX + (float)Math.cos(angle) * rx,
                    centerY + (float)Math.sin(angle) * ry));
        }
        drawEdges(canvas, root);
        for (MindmapData.Node node : branches) drawNode(canvas, node, false);
        drawNode(canvas, root, true);
        text(dp(10), Typeface.BOLD, 0xFF777064);
        canvas.drawText("DRAG & EXPLORE", w - dp(72), dp(43), paint);
    }

    private MindmapData.Node findRoot() {
        for (MindmapData.Node n : data.nodes) if (n.conceptName.equalsIgnoreCase(topic)) return n;
        Set<Long> targets = new HashSet<>();
        for (MindmapData.Edge e : data.edges) targets.add(e.targetNodeId);
        for (MindmapData.Node n : data.nodes) if (!targets.contains(n.id)) return n;
        return data.nodes.get(0);
    }

    private void drawEdges(Canvas canvas, MindmapData.Node root) {
        paint.setColor(0xFF34332D); paint.setStrokeWidth(dp(1.4f));
        paint.setStrokeCap(Paint.Cap.ROUND); paint.setStyle(Paint.Style.STROKE);
        Path path = new Path();
        for (MindmapData.Edge edge : data.edges) {
            PointF a = centers.get(edge.sourceNodeId), b = centers.get(edge.targetNodeId);
            if (a == null || b == null) continue;
            float radiusA = edge.sourceNodeId == root.id ? dp(43) : dp(39);
            float radiusB = edge.targetNodeId == root.id ? dp(43) : dp(39);
            float dx = b.x - a.x, dy = b.y - a.y, length = Math.max(1, (float)Math.hypot(dx, dy));
            float ux = dx / length, uy = dy / length;
            float sx = a.x + ux * radiusA, sy = a.y + uy * radiusA;
            float ex = b.x - ux * radiusB, ey = b.y - uy * radiusB;
            path.reset(); path.moveTo(sx, sy); path.quadTo((sx + ex) / 2f + dp(9), (sy + ey) / 2f, ex, ey);
            canvas.drawPath(path, paint);
            float angle = (float)Math.atan2(ey - sy, ex - sx), arrow = dp(7);
            Path head = new Path(); head.moveTo(ex, ey);
            head.lineTo(ex - arrow * (float)Math.cos(angle - .45), ey - arrow * (float)Math.sin(angle - .45));
            head.lineTo(ex - arrow * (float)Math.cos(angle + .45), ey - arrow * (float)Math.sin(angle + .45)); head.close();
            paint.setStyle(Paint.Style.FILL); canvas.drawPath(head, paint); paint.setStyle(Paint.Style.STROKE);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawNode(Canvas canvas, MindmapData.Node node, boolean root) {
        PointF p = centers.get(node.id); if (p == null) return;
        String status = learningStatusOverrides.containsKey(node.id)
                ? learningStatusOverrides.get(node.id) : node.learningStatus;
        int color = root ? 0xFFB985CB : 0xFFE8E6DB;
        if ("UNDERSTOOD".equals(status)) color = 0xFFA8CDB2;
        else if ("NEEDS_REVIEW".equals(status)) color = 0xFFE5A39B;
        float radius = dp(root ? 43 : 39);
        paint.setStyle(Paint.Style.FILL); paint.setColor(color);
        paint.setShadowLayer(dp(3), 0, dp(2), 0x33292821);
        canvas.drawCircle(p.x, p.y, radius, paint); paint.clearShadowLayer();
        text(dp(root ? 15 : 14), Typeface.NORMAL, 0xFF39372F);
        drawWrapped(canvas, node.conceptName, p.x, p.y, dp(root ? 68 : 62), dp(17), 3);
    }

    private void drawLegend(Canvas canvas, float w, float h) {
        float y = h - dp(29), x = w / 2f;
        paint.setColor(0xF7FFFDF8); paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(new RectF(x - dp(105), y - dp(17), x + dp(105), y + dp(13)), dp(18), dp(18), paint);
        legendItem(canvas, x - dp(72), y, 0xFFB985CB, "중심");
        legendItem(canvas, x, y, 0xFFA8CDB2, "이해");
        legendItem(canvas, x + dp(70), y, 0xFFE5A39B, "복습");
    }
    private void legendItem(Canvas c, float x, float y, int color, String label) {
        paint.setColor(color); c.drawCircle(x, y, dp(4), paint);
        text(dp(10), Typeface.NORMAL, 0xFF5E594F); c.drawText(label, x + dp(18), y + dp(3), paint);
    }
    private void drawWrapped(Canvas c, String value, float x, float y, float maxWidth, float lineHeight, int maxLines) {
        if (value == null) return;
        List<String> lines = new ArrayList<>(); StringBuilder line = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            String candidate = line.toString() + value.charAt(i);
            if (paint.measureText(candidate) > maxWidth && line.length() > 0) { lines.add(line.toString()); line.setLength(0); }
            line.append(value.charAt(i));
        }
        if (line.length() > 0) lines.add(line.toString());
        int shown = Math.min(maxLines, lines.size()); float startY = y - (shown - 1) * lineHeight / 2f + dp(4);
        for (int i = 0; i < shown; i++) {
            String s = lines.get(i); if (i == maxLines - 1 && lines.size() > maxLines) s += "…";
            c.drawText(s, x, startY + i * lineHeight, paint);
        }
    }
    private void text(float size, int style, int color) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(color); paint.setTextSize(size);
        paint.setTypeface(typeface == null ? Typeface.DEFAULT : Typeface.create(typeface, style));
        paint.setTextAlign(Paint.Align.CENTER);
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
