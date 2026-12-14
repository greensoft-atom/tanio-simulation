using System;
using System.Collections.Generic;
using UnityEngine.Animations;
using UnityEngine.Audio;
using UnityEngine.Playables;

namespace UnityEngine.Timeline;

public class TimelinePlayable : PlayableBehaviour
{
	private struct ConnectionCache
	{
		public Playable playable;

		public int port;

		public Playable parent;

		public float evalWeight;
	}

	private IntervalTree<RuntimeClipBase> m_IntervalTree = new IntervalTree<RuntimeClipBase>();

	private List<RuntimeClipBase> m_ActiveClips = new List<RuntimeClipBase>();

	private List<RuntimeClipBase> m_CurrentListOfActiveClips;

	private int m_ActiveBit = 0;

	private List<ITimelineEvaluateCallback> m_EvaluateCallbacks = new List<ITimelineEvaluateCallback>();

	private Dictionary<TrackAsset, ConnectionCache> m_PlayableCache = new Dictionary<TrackAsset, ConnectionCache>();

	public static ScriptPlayable<TimelinePlayable> Create(PlayableGraph graph, IEnumerable<TrackAsset> tracks, GameObject go, bool autoRebalance, bool createOutputs)
	{
		if (tracks == null)
		{
			throw new ArgumentNullException("Tracks list is null", "tracks");
		}
		if (go == null)
		{
			throw new ArgumentNullException("GameObject parameter is null", "go");
		}
		ScriptPlayable<TimelinePlayable> scriptPlayable = ScriptPlayable<TimelinePlayable>.Create(graph);
		TimelinePlayable behaviour = scriptPlayable.GetBehaviour();
		behaviour.Compile(graph, scriptPlayable, tracks, go, autoRebalance, createOutputs);
		return scriptPlayable;
	}

	public void Compile(PlayableGraph graph, Playable timelinePlayable, IEnumerable<TrackAsset> tracks, GameObject go, bool autoRebalance, bool createOutputs)
	{
		if (tracks == null)
		{
			throw new ArgumentNullException("Tracks list is null", "tracks");
		}
		if (go == null)
		{
			throw new ArgumentNullException("GameObject parameter is null", "go");
		}
		List<TrackAsset> list = new List<TrackAsset>(tracks);
		int capacity = list.Count * 2 + list.Count;
		m_CurrentListOfActiveClips = new List<RuntimeClipBase>(capacity);
		m_ActiveClips = new List<RuntimeClipBase>(capacity);
		List<TrackAsset> list2 = new List<TrackAsset>();
		foreach (TrackAsset item in list)
		{
			if (item.soloed)
			{
				list2.Add(item);
			}
		}
		if (list2.Count == 0)
		{
			list2 = list;
		}
		m_EvaluateCallbacks.Clear();
		m_PlayableCache.Clear();
		AllocateDefaultTracks(graph, timelinePlayable, list2, go);
		CompileTrackList(graph, timelinePlayable, list2, go, createOutputs);
	}

	private void AllocateDefaultTracks(PlayableGraph graph, Playable timelinePlayable, IList<TrackAsset> tracks, GameObject go)
	{
	}

	private void CompileTrackList(PlayableGraph graph, Playable timelinePlayable, IEnumerable<TrackAsset> tracks, GameObject go, bool createOutputs)
	{
		foreach (TrackAsset track in tracks)
		{
			if (track.compilable && !m_PlayableCache.ContainsKey(track))
			{
				track.SortClips();
				CreateTrackPlayable(graph, timelinePlayable, track, go, createOutputs);
			}
		}
	}

	private void CreateTrackOutput(PlayableGraph graph, TrackAsset track, Playable playable, int port)
	{
		if (track.isSubTrack)
		{
			return;
		}
		IEnumerable<PlayableBinding> outputs = track.outputs;
		foreach (PlayableBinding item in outputs)
		{
			if (item.streamType == DataStreamType.Animation)
			{
				AnimationPlayableOutput output = AnimationPlayableOutput.Create(graph, item.streamName, null);
				output.SetReferenceObject(item.sourceObject);
				output.SetSourcePlayable(playable);
				output.SetSourceInputPort(port);
				m_EvaluateCallbacks.Add(new AnimationOutputWeightProcessor(output));
				continue;
			}
			if (item.streamType == DataStreamType.Audio)
			{
				AudioPlayableOutput output2 = AudioPlayableOutput.Create(graph, item.streamName, null);
				output2.SetReferenceObject(item.sourceObject);
				output2.SetSourcePlayable(playable);
				output2.SetSourceInputPort(port);
				continue;
			}
			if (item.streamType == DataStreamType.None)
			{
				ScriptPlayableOutput output3 = ScriptPlayableOutput.Create(graph, item.streamName);
				output3.SetReferenceObject(item.sourceObject);
				output3.SetSourcePlayable(playable);
				output3.SetSourceInputPort(port);
				continue;
			}
			throw new NotImplementedException("Unsupported stream type");
		}
	}

	private static Playable CreatePlayableGraph(PlayableGraph graph, TrackAsset asset, GameObject go, IntervalTree<RuntimeClipBase> tree)
	{
		return asset.CreatePlayableGraph(graph, go, tree);
	}

	private Playable CreateTrackPlayable(PlayableGraph graph, Playable timelinePlayable, TrackAsset track, GameObject go, bool createOutputs)
	{
		if (!track.compilable)
		{
			return timelinePlayable;
		}
		if (m_PlayableCache.TryGetValue(track, out var value))
		{
			return value.playable;
		}
		if (track.name == "root")
		{
			return timelinePlayable;
		}
		TrackAsset trackAsset = track.parent as TrackAsset;
		Playable playable = ((!(trackAsset != null)) ? timelinePlayable : CreateTrackPlayable(graph, timelinePlayable, trackAsset, go, createOutputs));
		Playable playable2 = CreatePlayableGraph(graph, track, go, m_IntervalTree);
		bool flag = false;
		if (!playable2.IsValid())
		{
			throw new InvalidOperationException(string.Concat(track.name, "(", track.GetType(), ") did not produce a valid playable. Use the compilable property to indicate whether the track is valid for processing"));
		}
		if (playable.IsValid() && playable2.IsValid())
		{
			int inputCount = playable.GetInputCount();
			playable.SetInputCount(inputCount + 1);
			flag = graph.Connect(playable2, 0, playable, inputCount);
			playable.SetInputWeight(inputCount, 1f);
		}
		if (createOutputs && flag)
		{
			CreateTrackOutput(graph, track, playable, playable.GetInputCount() - 1);
		}
		CacheTrack(track, playable2, (!flag) ? (-1) : (playable.GetInputCount() - 1), playable);
		return playable2;
	}

	public override void PrepareFrame(Playable playable, FrameData info)
	{
		Evaluate(playable, info);
	}

	private void Evaluate(Playable playable, FrameData frameData)
	{
		if (m_IntervalTree == null)
		{
			return;
		}
		double time = playable.GetTime();
		m_ActiveBit = ((m_ActiveBit == 0) ? 1 : 0);
		m_CurrentListOfActiveClips.Clear();
		m_IntervalTree.IntersectsWith(DiscreteTime.GetNearestTick(time), m_ActiveBit, ref m_CurrentListOfActiveClips);
		for (int i = 0; i < m_ActiveClips.Count; i++)
		{
			RuntimeClipBase runtimeClipBase = m_ActiveClips[i];
			if (runtimeClipBase.intervalBit != m_ActiveBit)
			{
				runtimeClipBase.enable = false;
			}
		}
		for (int j = 0; j < m_CurrentListOfActiveClips.Count; j++)
		{
			m_CurrentListOfActiveClips[j].EvaluateAt(time, frameData);
		}
		m_ActiveClips.Clear();
		m_ActiveClips.AddRange(m_CurrentListOfActiveClips);
		int count = m_EvaluateCallbacks.Count;
		for (int k = 0; k < count; k++)
		{
			m_EvaluateCallbacks[k].Evaluate();
		}
	}

	private void CacheTrack(TrackAsset track, Playable playable, int port, Playable parent)
	{
		m_PlayableCache[track] = new ConnectionCache
		{
			playable = playable,
			port = port,
			parent = parent,
			evalWeight = 0f
		};
	}
}
