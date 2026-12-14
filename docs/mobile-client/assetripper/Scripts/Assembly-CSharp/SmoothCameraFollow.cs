using System.Collections;
using UnityEngine;

public class SmoothCameraFollow : MonoBehaviour
{
	private Camera mainCamera;

	private Transform playerTr;

	private Transform thisTransform;

	private Vector3 StartDistance;

	private Vector3 StartPos;

	private float startView;

	[Header("Values")]
	public float offset;

	public float smoothLerp;

	private void Awake()
	{
		mainCamera = GetComponent<Camera>();
		thisTransform = GetComponent<Transform>();
		StartPos = thisTransform.position;
		startView = mainCamera.fieldOfView;
		ResetPosition();
	}

	private void LateUpdate()
	{
		if (!(playerTr == null))
		{
			Vector3 position = playerTr.position;
			Vector3 vector = position + StartDistance;
			Vector3 vector2 = new Vector3(vector.x, vector.y, vector.z);
			float num = Vector3.Distance(vector2, thisTransform.position);
			if (num > offset)
			{
				thisTransform.position = Vector3.Lerp(thisTransform.position, vector2, smoothLerp * Time.deltaTime);
			}
		}
	}

	public void SetPlayer(Transform player)
	{
		playerTr = player;
		StartDistance = new Vector3(playerTr.position.x, thisTransform.position.y, playerTr.position.z - 20f) - playerTr.position;
	}

	private void ResetPosition()
	{
		thisTransform.position = StartPos;
	}

	public void IncreaseFieldOfView(float targetValue)
	{
		StopCoroutine("IncreaseFieldOfView_CR");
		StartCoroutine("IncreaseFieldOfView_CR", targetValue);
	}

	private IEnumerator IncreaseFieldOfView_CR(float targetValue)
	{
		float startValue = mainCamera.fieldOfView;
		float t = 0f;
		float lerpTime = 0.3f;
		while (t < 1f)
		{
			t += Time.deltaTime / lerpTime;
			mainCamera.fieldOfView = Mathf.Lerp(startValue, targetValue, t);
			yield return null;
		}
	}

	public void ResetFieldOfView()
	{
		mainCamera.fieldOfView = startView;
	}
}
