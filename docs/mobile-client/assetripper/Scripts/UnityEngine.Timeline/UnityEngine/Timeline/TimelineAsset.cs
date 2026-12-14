using System;
using System.Collections.Generic;
using UnityEngine.Playables;

namespace UnityEngine.Timeline;

[Serializable]
public class TimelineAsset : PlayableAsset, ISerializationCallbackReceiver, ITimelineClipAsset, IPropertyPreview
{
	public enum SequenceUpdateMode
	{
		TimeBased = 0,
		ParameterBased = 1,
		ParentSequence = 2
	}

	public enum MediaType
	{
		Animation = 0,
		Audio = 1,
		Video = 2,
		Script = 3,
		Hybrid = 4,
		Group = 5
	}

	public enum DurationMode
	{
		BasedOnClips = 0,
		FixedLength = 1
	}

	[Serializable]
	public class EditorSettings
	{
		internal static readonly float kDefaultFPS = 60f;

		[HideInInspector]
		[SerializeField]
		public float fps = kDefaultFPS;
	}

	[HideInInspector]
	[SerializeField]
	private int m_Id;

	[HideInInspector]
	[SerializeField]
	private int m_NextId;

	[HideInInspector]
	[SerializeField]
	private List<TrackAsset> m_Tracks;

	[HideInInspector]
	[SerializeField]
	private double m_FixedDuration;

	[NonSerialized]
	[HideInInspector]
	private TrackAsset[] m_CacheOutputTracks;

	[NonSerialized]
	[HideInInspector]
	private List<TrackAsset> m_CacheFlattenedTracks;

	[HideInInspector]
	[SerializeField]
	private EditorSettings m_EditorSettings = new EditorSettings();

	[SerializeField]
	public SequenceUpdateMode m_UpdateMode = SequenceUpdateMode.TimeBased;

	[SerializeField]
	public string m_ParameterName = "";

	[SerializeField]
	public DurationMode m_DurationMode;

	public EditorSettings editorSettings => m_EditorSettings;

	public override double duration
	{
		get
		{
			if (m_DurationMode == DurationMode.BasedOnClips)
			{
				return CalculateDuration();
			}
			return m_FixedDuration;
		}
	}

	public double fixedDuration
	{
		get
		{
			DiscreteTime discreteTime = (DiscreteTime)m_FixedDuration;
			if (discreteTime <= 0)
			{
				return 0.0;
			}
			return (double)discreteTime.OneTickBefore();
		}
		set
		{
			m_FixedDuration = Math.Max(0.0, value);
		}
	}

	public DurationMode durationMode
	{
		get
		{
			return m_DurationMode;
		}
		set
		{
			m_DurationMode = value;
		}
	}

	public override IEnumerable<PlayableBinding> outputs
	{
		get
		{
			foreach (TrackAsset outputTracks in GetOutputTracks())
			{
				foreach (PlayableBinding output in outputTracks.outputs)
				{
					yield return output;
				}
			}
		}
	}

	public ClipCaps clipCaps
	{
		get
		{
			ClipCaps clipCaps = ClipCaps.All;
			foreach (TrackAsset track in m_Tracks)
			{
				TimelineClip[] clips = track.clips;
				foreach (TimelineClip timelineClip in clips)
				{
					clipCaps &= timelineClip.clipCaps;
				}
			}
			return clipCaps;
		}
	}

	public int outputTrackCount
	{
		get
		{
			GetOutputTracks();
			return m_CacheOutputTracks.Length;
		}
	}

	public int rootTrackCount => m_Tracks.Count;

	internal int id
	{
		get
		{
			return m_Id;
		}
		set
		{
			m_Id = value;
		}
	}

	internal IEnumerable<TrackAsset> flattenedTracks
	{
		get
		{
			if (m_CacheFlattenedTracks == null)
			{
				m_CacheFlattenedTracks = new List<TrackAsset>(m_Tracks);
				foreach (TrackAsset track in m_Tracks)
				{
					AddSubTracksRecursive(track, ref m_CacheFlattenedTracks);
				}
			}
			return m_CacheFlattenedTracks;
		}
	}

	internal List<TrackAsset> tracks => m_Tracks;

	public TrackAsset GetRootTrack(int index)
	{
		return m_Tracks[index];
	}

	public IEnumerable<TrackAsset> GetRootTracks()
	{
		return m_Tracks;
	}

	public TrackAsset GetOutputTrack(int index)
	{
		UpdateOutputTrackCache();
		return m_CacheOutputTracks[index];
	}

	public IEnumerable<TrackAsset> GetOutputTracks()
	{
		UpdateOutputTrackCache();
		return m_CacheOutputTracks;
	}

	private void UpdateOutputTrackCache()
	{
		if (m_CacheOutputTracks != null)
		{
			return;
		}
		List<TrackAsset> list = new List<TrackAsset>();
		foreach (TrackAsset flattenedTrack in flattenedTracks)
		{
			if (flattenedTrack != null && flattenedTrack.mediaType != MediaType.Group && !flattenedTrack.isSubTrack)
			{
				list.Add(flattenedTrack);
			}
		}
		m_CacheOutputTracks = list.ToArray();
	}

	public void OnEnable()
	{
		if (m_Tracks == null)
		{
			m_Tracks = new List<TrackAsset>();
		}
		m_Tracks.RemoveAll((TrackAsset t) => t == null);
	}

	internal void AddTrackInternal(TrackAsset track)
	{
		m_Tracks.Add(track);
		track.parent = this;
		Invalidate();
	}

	internal void AddTrackBefore(TrackAsset track, TrackAsset before)
	{
		AddTrackInternal(track);
		MoveTracks(new List<TrackAsset> { track }, before, up: true);
	}

	internal void AddTrackAfter(TrackAsset track, TrackAsset after)
	{
		AddTrackInternal(track);
		MoveTracks(new List<TrackAsset> { track }, after, up: false);
	}

	internal void MoveTracks(List<TrackAsset> tracks, TrackAsset insertAfterAsset, bool up)
	{
		List<TrackAsset> list = new List<TrackAsset>(m_Tracks);
		for (int i = 0; i < tracks.Count; i++)
		{
			list.Remove(tracks[i]);
		}
		int num = list.IndexOf(insertAfterAsset);
		num = ((!up) ? (num + 1) : Math.Max(num - 1, 0));
		if (num < 0)
		{
			Debug.LogError("target track not found");
			return;
		}
		for (int j = 0; j < tracks.Count; j++)
		{
			num = ((!up) ? Math.Min(num, list.Count) : Math.Max(num, 0));
			list.Insert(num, tracks[j]);
		}
		m_Tracks = list;
	}

	internal void RemoveTrack(TrackAsset track)
	{
		m_Tracks.Remove(track);
		Invalidate();
		TrackAsset trackAsset = track.parent as TrackAsset;
		if (trackAsset != null)
		{
			trackAsset.RemoveSubTrack(track);
		}
	}

	internal int GenerateNewId()
	{
		m_NextId++;
		return GetInstanceID().GetHashCode().CombineHash(m_NextId.GetHashCode());
	}

	public override Playable CreatePlayable(PlayableGraph graph, GameObject go)
	{
		bool autoRebalance = false;
		bool createOutputs = graph.GetPlayableCount() == 0;
		ScriptPlayable<TimelinePlayable> scriptPlayable = TimelinePlayable.Create(graph, GetOutputTracks(), go, autoRebalance, createOutputs);
		return (!scriptPlayable.IsValid()) ? Playable.Null : ((Playable)scriptPlayable);
	}

	void ISerializationCallbackReceiver.OnAfterDeserialize()
	{
		Invalidate();
	}

	void ISerializationCallbackReceiver.OnBeforeSerialize()
	{
	}

	public void GatherProperties(PlayableDirector director, IPropertyCollector driver)
	{
		IEnumerable<TrackAsset> outputTracks = GetOutputTracks();
		foreach (TrackAsset item in outputTracks)
		{
			item.GatherProperties(director, driver);
		}
	}

	internal void Invalidate()
	{
		m_CacheOutputTracks = null;
		m_CacheFlattenedTracks = null;
	}

	private double CalculateDuration()
	{
		IEnumerable<TrackAsset> enumerable = flattenedTracks;
		DiscreteTime discreteTime = new DiscreteTime(0);
		foreach (TrackAsset item in enumerable)
		{
			discreteTime = DiscreteTime.Max(discreteTime, (DiscreteTime)item.end);
		}
		if (discreteTime <= 0)
		{
			return 0.0;
		}
		return (double)discreteTime.OneTickBefore();
	}

	private static void AddSubTracksRecursive(TrackAsset track, ref List<TrackAsset> allTracks)
	{
		if (track == null || track.subTracks == null || track.subTracks.Count == 0)
		{
			return;
		}
		allTracks.AddRange(track.subTracks);
		foreach (TrackAsset subTrack in track.subTracks)
		{
			AddSubTracksRecursive(subTrack, ref allTracks);
		}
	}

	public TrackAsset CreateTrack(Type type, TrackAsset parent, string name)
	{
		if (parent != null && parent.timelineAsset != this)
		{
			throw new InvalidOperationException("Addtrack cannot parent to a track not in the Timeline");
		}
		if (!typeof(TrackAsset).IsAssignableFrom(type))
		{
			throw new InvalidOperationException("Supplied type must be a track asset");
		}
		if (parent != null && !TimelineCreateUtilities.ValidateParentTrack(parent, type))
		{
			throw new InvalidOperationException("Cannot assign a child of type " + type.Name + "to a parent of type " + parent.GetType().Name);
		}
		PlayableAsset masterAsset = ((!(parent != null)) ? ((PlayableAsset)this) : ((PlayableAsset)parent));
		string text = name;
		if (string.IsNullOrEmpty(text))
		{
			text = type.Name;
		}
		string text2 = TimelineCreateUtilities.GenerateUniqueActorName(this, text);
		TrackAsset trackAsset = AllocateTrack(parent, text2, type);
		if (trackAsset != null)
		{
			trackAsset.name = text2;
			TimelineCreateUtilities.SaveAssetIntoObject(trackAsset, masterAsset);
		}
		return trackAsset;
	}

	public T CreateTrack<T>(TrackAsset parent, string name) where T : TrackAsset, new()
	{
		return (T)CreateTrack(typeof(T), parent, name);
	}

	public bool DeleteClip(TimelineClip clip)
	{
		if (clip == null || clip.parentTrack == null)
		{
			return false;
		}
		if (this != clip.parentTrack.timelineAsset)
		{
			Debug.LogError("Cannot delete a clip from this timeline");
			return false;
		}
		if (clip.curves != null)
		{
			TimelineUndo.PushDestroyUndo(this, clip.parentTrack, clip.curves, "Delete Curves");
		}
		if (clip.asset != null)
		{
			DeleteRecordedAnimation(clip);
			TimelineUndo.PushDestroyUndo(this, clip.parentTrack, clip.asset, "Delete Clip Asset");
		}
		TrackAsset parentTrack = clip.parentTrack;
		parentTrack.RemoveClip(clip);
		parentTrack.CalculateExtrapolationTimes();
		return true;
	}

	public bool DeleteTrack(TrackAsset track)
	{
		if (track.timelineAsset != this)
		{
			return false;
		}
		TrackAsset trackAsset = track.parent as TrackAsset;
		if (trackAsset != null)
		{
		}
		if (track.subTracks != null)
		{
			IEnumerable<TrackAsset> childTracks = track.GetChildTracks();
			foreach (TrackAsset item in childTracks)
			{
				DeleteTrack(item);
			}
		}
		DeleteRecordingClip(track);
		List<TimelineClip> list = new List<TimelineClip>(track.clips);
		foreach (TimelineClip item2 in list)
		{
			DeleteClip(item2);
		}
		RemoveTrack(track);
		TimelineUndo.PushDestroyUndo(this, this, track, "Delete Track");
		return true;
	}

	internal TrackAsset AllocateTrack(TrackAsset parent, string name, Type trackType)
	{
		if (parent != null && parent.timelineAsset != this)
		{
			throw new InvalidOperationException("Addtrack cannot parent to a track not in the Timeline");
		}
		if (!typeof(TrackAsset).IsAssignableFrom(trackType))
		{
			throw new InvalidOperationException("Supplied type must be a track asset");
		}
		TrackAsset trackAsset = null;
		trackAsset = ScriptableObject.CreateInstance(trackType) as TrackAsset;
		if (parent != null)
		{
			trackAsset.parent = parent;
		}
		else
		{
			trackAsset.parent = this;
		}
		trackAsset.name = name;
		if (parent != null)
		{
			parent.subTracks.Add(trackAsset);
		}
		else
		{
			AddTrackInternal(trackAsset);
		}
		Invalidate();
		return trackAsset;
	}

	private void DeleteRecordingClip(TrackAsset track)
	{
		AnimationTrack animationTrack = track as AnimationTrack;
		if (!(animationTrack == null) && !(animationTrack.animClip == null))
		{
			TimelineUndo.PushDestroyUndo(this, track, animationTrack.animClip, "Delete Track");
		}
	}

	private void DeleteRecordedAnimation(TimelineClip clip)
	{
		if (clip == null)
		{
			return;
		}
		if (clip.curves != null)
		{
			TimelineUndo.PushDestroyUndo(this, clip.parentTrack, clip.curves, "Delete Parameters");
		}
		if (clip.recordable)
		{
			AnimationPlayableAsset animationPlayableAsset = clip.asset as AnimationPlayableAsset;
			if (!(animationPlayableAsset == null) && !(animationPlayableAsset.clip == null))
			{
				TimelineUndo.PushDestroyUndo(this, animationPlayableAsset, animationPlayableAsset.clip, "Delete Recording");
			}
		}
	}
}
