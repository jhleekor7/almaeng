package com.example.almaeng;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Parsed response from POST /api/v1/mindmaps. */
public final class MindmapData {
    public final long mapId;
    public final String sourceText;
    public final int depth;
    public final String generationStatus;
    public final List<Node> nodes;
    public final List<Edge> edges;

    private MindmapData(long mapId, String sourceText, int depth, String generationStatus,
                        List<Node> nodes, List<Edge> edges) {
        this.mapId = mapId;
        this.sourceText = sourceText;
        this.depth = depth;
        this.generationStatus = generationStatus;
        this.nodes = Collections.unmodifiableList(nodes);
        this.edges = Collections.unmodifiableList(edges);
    }

    public static final class Node {
        public final long id;
        public final String conceptName;
        public final String description;
        public final String learningStatus;

        private Node(long id, String conceptName, String description, String learningStatus) {
            this.id = id;
            this.conceptName = conceptName;
            this.description = description;
            this.learningStatus = learningStatus;
        }
    }

    public static final class Edge {
        public final long id;
        public final long sourceNodeId;
        public final long targetNodeId;
        public final String relationshipLabel;

        private Edge(long id, long sourceNodeId, long targetNodeId, String relationshipLabel) {
            this.id = id;
            this.sourceNodeId = sourceNodeId;
            this.targetNodeId = targetNodeId;
            this.relationshipLabel = relationshipLabel;
        }
    }

    public static MindmapData fromJson(JSONObject json) throws JSONException {
        String sourceText = json.optString("sourceText", "").trim();
        int depth = json.optInt("depth", 0);
        String generationStatus = json.optString("generationStatus", "");
        JSONArray nodeArray = json.optJSONArray("nodes");
        if (nodeArray == null) {
            throw new JSONException("응답에 개념 노드 목록이 없습니다.");
        }

        List<Node> nodes = new ArrayList<>();
        Set<Long> nodeIds = new HashSet<>();
        for (int i = 0; i < nodeArray.length(); i++) {
            JSONObject item = nodeArray.getJSONObject(i);
            long id = item.getLong("nodeId");
            String name = item.optString("conceptName", "").trim();
            if (name.isEmpty() || !nodeIds.add(id)) {
                throw new JSONException("개념 노드 정보가 올바르지 않습니다.");
            }
            nodes.add(new Node(id, name,
                    item.optString("description", ""),
                    item.optString("learningStatus", "")));
        }

        List<Edge> edges = new ArrayList<>();
        JSONArray edgeArray = json.optJSONArray("edges");
        if (edgeArray != null) {
            for (int i = 0; i < edgeArray.length(); i++) {
                JSONObject item = edgeArray.getJSONObject(i);
                long sourceId = item.getLong("sourceNodeId");
                long targetId = item.getLong("targetNodeId");
                if (!nodeIds.contains(sourceId) || !nodeIds.contains(targetId)) {
                    throw new JSONException("노드 연결 정보가 올바르지 않습니다.");
                }
                edges.add(new Edge(item.optLong("edgeId", i + 1L), sourceId, targetId,
                        item.optString("relationshipLabel", "")));
            }
        }

        return new MindmapData(json.optLong("mapId", -1L), sourceText, depth,
                generationStatus, nodes, edges);
    }
}
