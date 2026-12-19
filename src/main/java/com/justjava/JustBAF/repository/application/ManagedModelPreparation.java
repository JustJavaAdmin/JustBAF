package com.justjava.justbaf.repository.application;

import com.justjava.justbaf.repository.api.*;
import org.springframework.stereotype.Service;
import org.w3c.dom.Element;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

@Service
public class ManagedModelPreparation implements ModelPreparation {
    private static final String BPMN="http://www.omg.org/spec/BPMN/20100524/MODEL";
    private static final String FLOWABLE="http://flowable.org/bpmn";
    private final ModelInspector inspector;
    public ManagedModelPreparation(ModelInspector inspector) {this.inspector=inspector;}
    public PreparedModel prepare(byte[] original,Set<String> users,Map<String,String> services,Set<String> variables,Map<String,String> endOutcomes) {
        inspector.inspect(original);
        try {
            var factory=DocumentBuilderFactory.newInstance(); factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
            var document=factory.newDocumentBuilder().parse(new ByteArrayInputStream(original));
            var elements=document.getElementsByTagNameNS(BPMN,"*");
            var foundUsers=new HashSet<String>();var foundServices=new HashSet<String>();
            var foundEnds=new HashSet<String>();
            var nodes=new HashSet<String>();var edges=new HashMap<String,List<String>>();
            String start=null;int ends=0;
            for(int i=0;i<elements.getLength();i++) {
                var e=(Element)elements.item(i);String kind=e.getLocalName(),id=e.getAttribute("id");
                if(Set.of("parallelGateway","subProcess").contains(kind)) throw new IllegalArgumentException("Parallel/subprocess execution is not yet in the managed profile");
                if(Set.of("startEvent","endEvent","userTask","serviceTask","exclusiveGateway").contains(kind)) {
                    if(id.isBlank() || !nodes.add(id)) throw new IllegalArgumentException("Every flow node requires a unique ID");
                    if(kind.equals("startEvent")) {if(start!=null) throw new IllegalArgumentException("Exactly one start is required");start=id;}
                    if(kind.equals("endEvent")) {ends++;foundEnds.add(id);}
                }
                if(kind.equals("conditionExpression")) {
                    String text=e.getTextContent().strip();String variable=text.substring(2,text.length()-1);
                    if(!variables.contains(variable)) throw new IllegalArgumentException("Routing variable is not produced by a binding: "+variable);
                }
                if(kind.equals("extensionElements") && e.hasChildNodes()) {
                    for(var child=e.getFirstChild();child!=null;child=child.getNextSibling())
                        if(child instanceof Element) throw new IllegalArgumentException("Imported executable extensions are prohibited");
                }
                if(kind.equals("userTask")) foundUsers.add(id);
                if(kind.equals("serviceTask")) foundServices.add(id);
                if(kind.equals("sequenceFlow")) edges.computeIfAbsent(e.getAttribute("sourceRef"),k -> new ArrayList<>()).add(e.getAttribute("targetRef"));
            }
            if(start==null || ends==0 || !foundUsers.equals(users) || !foundServices.equals(services.keySet()))
                throw new IllegalArgumentException("Start/end and every activity binding must match the imported model");
            if(nodes.size()>200) throw new IllegalArgumentException("Managed model exceeds 200 flow nodes");
            if(!foundEnds.equals(endOutcomes.keySet()) || foundEnds.size()>20
                    || endOutcomes.values().stream().anyMatch(v -> !Set.of("APPROVED","REJECTED","COMPLETED").contains(v)))
                throw new IllegalArgumentException("Every end event needs an explicit supported business outcome (maximum 20 ends)");
            if(services.values().stream().anyMatch(v -> !"notification.enqueue".equals(v)))
                throw new IllegalArgumentException("Only the registered notification.enqueue local capability is supported");
            var indegrees=new HashMap<String,Integer>();nodes.forEach(n -> indegrees.put(n,0));
            edges.forEach((from,targets) -> {if(!nodes.contains(from)) throw new IllegalArgumentException("Unknown flow source");
                for(var target:targets) {if(!nodes.contains(target)) throw new IllegalArgumentException("Unknown flow target");indegrees.merge(target,1,Integer::sum);}});
            var reachable=new HashSet<String>();var queue=new ArrayDeque<String>();queue.add(start);
            while(!queue.isEmpty()) {var next=queue.remove();if(reachable.add(next)) queue.addAll(edges.getOrDefault(next,List.of()));}
            if(!reachable.equals(nodes)) throw new IllegalArgumentException("Every node must be reachable from start");
            var zero=new ArrayDeque<String>();indegrees.forEach((n,d) -> {if(d==0) zero.add(n);});int visited=0;
            while(!zero.isEmpty()) {String n=zero.remove();visited++;for(String target:edges.getOrDefault(n,List.of())) if(indegrees.merge(target,-1,Integer::sum)==0) zero.add(target);}
            if(visited!=nodes.size()) throw new IllegalArgumentException("Loops require a later explicitly tested execution profile");
            document.getDocumentElement().setAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI,"xmlns:flowable",FLOWABLE);
            var userElements=document.getElementsByTagNameNS(BPMN,"userTask");
            for(int i=0;i<userElements.getLength();i++) {
                Element e=(Element)userElements.item(i);var extensions=document.createElementNS(BPMN,"extensionElements");
                var listener=document.createElementNS(FLOWABLE,"flowable:taskListener");
                listener.setAttribute("event","create");listener.setAttribute("delegateExpression","${justBafTaskListener}");
                extensions.appendChild(listener);e.insertBefore(extensions,e.getFirstChild());
            }
            var serviceElements=document.getElementsByTagNameNS(BPMN,"serviceTask");
            for(int i=0;i<serviceElements.getLength();i++) ((Element)serviceElements.item(i)).setAttributeNS(FLOWABLE,"flowable:delegateExpression","${justBafActivityDelegate}");
            var endElements=document.getElementsByTagNameNS(BPMN,"endEvent");
            for(int i=0;i<endElements.getLength();i++) {
                Element e=(Element)endElements.item(i);var extensions=document.createElementNS(BPMN,"extensionElements");
                var listener=document.createElementNS(FLOWABLE,"flowable:executionListener");
                listener.setAttribute("event","start");listener.setAttribute("delegateExpression","${justBafEndListener}");
                extensions.appendChild(listener);e.insertBefore(extensions,e.getFirstChild());
            }
            var transformers=TransformerFactory.newInstance();transformers.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
            transformers.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");transformers.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET,"");
            var transformer=transformers.newTransformer();transformer.setOutputProperty(OutputKeys.ENCODING,"UTF-8");
            var output=new ByteArrayOutputStream();transformer.transform(new DOMSource(document),new StreamResult(output));
            byte[] prepared=output.toByteArray();
            return new PreparedModel(prepared,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(prepared)));
        } catch(IllegalArgumentException ex) {throw ex;} catch(Exception ex) {throw new IllegalArgumentException("Model preparation failed safely",ex);}
    }
}
